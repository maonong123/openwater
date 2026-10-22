package org.openwater.payment.outbox;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.payment.outbox.mapper.PaymentOutboxMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 支付落账 outbox 服务单测（Phase ③ B3，全 Mockito）：
 * rememberPending PENDING 幸存行字段/独立提交语义（REQUIRES_NEW 事务边界由容器承接，
 * 单测面断言=insert 携 PENDING 行）、uk 幂等吞并、confirm 条件口径、markFailed 退避算术
 * （2^retry×30s 封顶 30min 一例双断言）。
 * 陷阱预防（spec §9）：markFailed 走 lambdaQuery——entityClass 直注+TableInfo 列缓存。
 */
@ExtendWith(MockitoExtension.class)
class PaymentOutboxServiceImplTest {

    @Mock PaymentOutboxMapper mapper;
    @InjectMocks PaymentOutboxServiceImpl service;

    @Captor ArgumentCaptor<PaymentOutbox> rowCaptor;
    @Captor ArgumentCaptor<UpdateWrapper<PaymentOutbox>> wrapperCaptor;
    @Captor ArgumentCaptor<LambdaQueryWrapper<PaymentOutbox>> selectWrapperCaptor;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), PaymentOutbox.class);
    }

    @BeforeEach
    void setUp() {
        // 陷阱预防（spec §9）：MP 3.5.7 ServiceImpl 懒解析需真 MybatisMapperProxy，Mockito 纯 mock
        // 必抛 MybatisPlusException——entityClass/baseMapper 直注（PaymentServiceImplTest 同款先例）
        ReflectionTestUtils.setField(service, "entityClass", PaymentOutbox.class);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
    }

    @Test
    void rememberPendingWritesPendingSurvivorRow() {
        // REQUIRES_NEW 独立提交语义备案：主事务回滚时本行必须幸存——insert 为独立事务内唯一写
        assertDoesNotThrow(() -> service.rememberPending("BILL_SETTLE", "P-1", "{\"billNo\":\"B-1\",\"paidAmount\":100}"));

        verify(mapper).insert(rowCaptor.capture());
        PaymentOutbox row = rowCaptor.getValue();
        assertEquals("BILL_SETTLE", row.getEventType());
        assertEquals("P-1", row.getBusinessNo());
        assertEquals("{\"billNo\":\"B-1\",\"paidAmount\":100}", row.getPayload());
        assertEquals(0, row.getStatus());
        assertEquals(0, row.getRetryCount());
        assertNull(row.getNextRetryTime());
    }

    @Test
    void rememberPendingSwallowsDuplicateKeyAsIdempotent() {
        // uk_pob_event_biz 防重放（R-P3-9）：撞既有幸存行 → 幂等吞并不阻断回调主流程
        when(mapper.insert(any(PaymentOutbox.class))).thenThrow(new DuplicateKeyException("uk_pob_event_biz"));

        assertDoesNotThrow(() -> service.rememberPending("BILL_SETTLE", "P-1", "{}"));

        verify(mapper).insert(any(PaymentOutbox.class));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void confirmUpdatesPendingToConfirmedByBusinessNo() {
        service.confirm("BILL_SETTLE", "P-1");

        verify(mapper).update(any(), wrapperCaptor.capture());
        UpdateWrapper<PaymentOutbox> wrapper = wrapperCaptor.getValue();
        String segment = wrapper.getSqlSegment();
        assertTrue(segment.contains("business_no"));
        assertTrue(segment.contains("status"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("P-1"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(0));
        assertTrue(wrapper.getSqlSet().contains("status"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(1));
        // T7-R（评审 P1-1）证据：守卫放宽 in(0,2)——IN 参数对含 2（COMPENSATING），job 路径可达 CONFIRMED
        assertTrue(segment.contains("IN"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(2));
    }

    @Test
    void confirmTwoKeysMatchesUkTuple() {
        // P4-B2 双键化（三参化对齐 markFailed uk 二元组）：event_type+business_no 双列入过滤
        service.confirm("BILL_SETTLE", "P-1");

        verify(mapper).update(any(), wrapperCaptor.capture());
        UpdateWrapper<PaymentOutbox> wrapper = wrapperCaptor.getValue();
        String segment = wrapper.getSqlSegment();
        assertTrue(segment.contains("event_type"));
        assertTrue(segment.contains("business_no"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("BILL_SETTLE"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("P-1"));
        // 守卫仍 in(0,2) 不动（R-P4-9）
        assertTrue(segment.contains("IN"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(2));
    }

    @Test
    void confirmLegacySingleKeySkipsEventTypeFilter() {
        // 兼容垫片：单键 confirm → event_type=null 不过滤（仅 business_no），语义等价现业务单值
        service.confirm(null, "P-1");

        verify(mapper).update(any(), wrapperCaptor.capture());
        UpdateWrapper<PaymentOutbox> wrapper = wrapperCaptor.getValue();
        assertTrue(!wrapper.getSqlSegment().contains("event_type"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("P-1"));
    }

    @Test
    void markFailedAtMaxRetryEntersTerminalState() {
        // P4-B2 退避终态：retry 9→10（≥MAX_RETRY）→ 不回 PENDING，保持 COMPENSATING 终态驻留
        PaymentOutbox row = new PaymentOutbox();
        row.setId(3L);
        row.setBusinessNo("P-3");
        row.setStatus(2);
        row.setRetryCount(9);
        when(mapper.selectList(any())).thenReturn(List.of(row));

        service.markFailed("BILL_SETTLE", "P-3", "远程超时");

        ArgumentCaptor<PaymentOutbox> c = ArgumentCaptor.forClass(PaymentOutbox.class);
        verify(mapper).updateById(c.capture());
        PaymentOutbox updated = c.getValue();
        assertEquals(10, updated.getRetryCount());
        // 终态：status 保持 COMPENSATING（2），不回 0；next_retry_time 置空（扫描天然排除）
        assertEquals(2, updated.getStatus());
        assertNull(updated.getNextRetryTime());
        // last_error 前缀 MAX_RETRY: 标记
        assertEquals("MAX_RETRY:远程超时", updated.getLastError());
    }

    @Test
    void markFailedAtNineRetriesStillBacksOffNormally() {
        // 边界另一翼：retry 8→9（<MAX_RETRY）→ 照旧回 PENDING + 退避
        PaymentOutbox row = new PaymentOutbox();
        row.setId(4L);
        row.setBusinessNo("P-4");
        row.setStatus(2);
        row.setRetryCount(8);
        when(mapper.selectList(any())).thenReturn(List.of(row));

        service.markFailed("BILL_SETTLE", "P-4", "db down");

        ArgumentCaptor<PaymentOutbox> c = ArgumentCaptor.forClass(PaymentOutbox.class);
        verify(mapper).updateById(c.capture());
        PaymentOutbox updated = c.getValue();
        assertEquals(9, updated.getRetryCount());
        assertEquals(0, updated.getStatus());
        assertNotNull(updated.getNextRetryTime());
        assertEquals("db down", updated.getLastError());
    }

    @Test
    void markFailedBackoffGrowsThenCappedAtThirtyMinutes() {
        PaymentOutbox first = new PaymentOutbox();
        first.setId(1L);
        first.setBusinessNo("P-1");
        first.setStatus(2);
        first.setRetryCount(0);
        PaymentOutbox capped = new PaymentOutbox();
        capped.setId(2L);
        capped.setBusinessNo("P-2");
        capped.setStatus(2);
        capped.setRetryCount(6);
        when(mapper.selectList(any())).thenReturn(List.of(first), List.of(capped));

        LocalDateTime before1 = LocalDateTime.now();
        service.markFailed("BILL_SETTLE", "P-1", "账单不存在：B-1");
        LocalDateTime after1 = LocalDateTime.now();

        // 测试内独立 captor（@Captor 字段跨 verify 会累积捕获值，getAllValues 索引漂移——陷阱预防备案）
        ArgumentCaptor<PaymentOutbox> c1 = ArgumentCaptor.forClass(PaymentOutbox.class);
        verify(mapper).updateById(c1.capture());
        PaymentOutbox updatedFirst = c1.getValue();
        assertEquals(1, updatedFirst.getRetryCount());
        assertEquals(0, updatedFirst.getStatus());
        assertEquals("账单不存在：B-1", updatedFirst.getLastError());
        // 首次失败退避=2^1×30=60s（区间夹逼防 now 抖动）
        assertTrue(updatedFirst.getNextRetryTime().isAfter(before1.plusSeconds(59)));
        assertTrue(updatedFirst.getNextRetryTime().isBefore(after1.plusSeconds(61)));

        LocalDateTime before2 = LocalDateTime.now();
        service.markFailed("BILL_SETTLE", "P-2", "db down");
        LocalDateTime after2 = LocalDateTime.now();

        ArgumentCaptor<PaymentOutbox> c2 = ArgumentCaptor.forClass(PaymentOutbox.class);
        verify(mapper, times(2)).updateById(c2.capture());
        PaymentOutbox updatedCapped = c2.getAllValues().get(1);
        assertEquals(7, updatedCapped.getRetryCount());
        // 2^7×30=3840s > 1800s → 封顶 30min
        assertNotNull(updatedCapped.getNextRetryTime());
        assertTrue(updatedCapped.getNextRetryTime().isAfter(before2.plusSeconds(1799)));
        assertTrue(updatedCapped.getNextRetryTime().isBefore(after2.plusSeconds(1801)));

        // T7-R（评审 P2-1）证据：定位过滤补全 uk 二元组——selectList wrapper 含 event_type+business_no 双列
        verify(mapper, times(2)).selectList(selectWrapperCaptor.capture());
        String querySegment = selectWrapperCaptor.getAllValues().get(0).getSqlSegment();
        assertTrue(querySegment.contains("event_type"));
        assertTrue(querySegment.contains("business_no"));
    }
}
