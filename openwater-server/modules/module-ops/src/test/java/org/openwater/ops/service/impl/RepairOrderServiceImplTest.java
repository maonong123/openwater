package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
// 备案（plan Task 5 Step 1 块 import 遗漏 @InjectMocks——逐字块编译真值冲突，最小补 import，先例 446d8ce T4 同款补法）
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.ops.entity.RepairOrder;
import org.openwater.ops.mapper.RepairOrderMapper;
import org.openwater.ops.service.AlarmService;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * RepairOrderServiceImpl 单测（T5）：创建默认值/报警联动闭环/三态状态机/统计时效。
 * 陷阱预防（spec §9）：MP 3.5.7 ServiceImpl.getEntityClass() 懒解析需真 MybatisMapperProxy，
 * Mockito 纯 mock 必抛 MybatisPlusException——直注 entityClass 绕开（T4 同款先例）。
 */
@ExtendWith(MockitoExtension.class)
class RepairOrderServiceImplTest {

    @Mock
    private RepairOrderMapper mapper;

    @Mock
    private AlarmService alarmService;

    @InjectMocks
    RepairOrderServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), RepairOrder.class);
    }

    @BeforeEach
    void setUp() {
        // 陷阱预防（spec §9）：lambdaQuery 懒解析兜底
        ReflectionTestUtils.setField(service, "entityClass", RepairOrder.class);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
    }

    private RepairOrder order() {
        RepairOrder o = new RepairOrder();
        o.setTitle("表井渗漏维修");
        return o;
    }

    @Test
    void createRequiresTitle() {
        RepairOrder o = order();
        o.setTitle(" ");
        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(o, "admin"));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("工单标题不能为空"));
        verify(mapper, never()).insert(any(RepairOrder.class));
    }

    @Test
    void createGeneratesOrderNoAndDefaults() {
        RepairOrder o = order();
        RepairOrder saved = service.create(o, "admin");
        assertNotNull(saved.getOrderNo());
        assertTrue(saved.getOrderNo().startsWith("WO-"));
        assertEquals(RepairOrder.ST_PENDING, saved.getStatus());
        assertEquals(RepairOrder.TYPE_REPAIR, saved.getOrderType());
        assertEquals(1, saved.getPriority());
        verify(alarmService, never()).handle(any(), anyString(), anyString());
    }

    @Test
    void createClosesAlarmWhenAlarmIdPresent() {
        RepairOrder o = order();
        o.setAlarmId(9L);
        service.create(o, "admin");
        verify(alarmService).handle(eq(9L), contains("已转工单处理"), eq("admin"));
    }

    @Test
    void createAlarmLinkFailureDoesNotBlock() {
        RepairOrder o = order();
        o.setAlarmId(9L);
        doThrow(new RuntimeException("boom")).when(alarmService).handle(any(), anyString(), anyString());
        RepairOrder saved = service.create(o, "admin");
        assertNotNull(saved.getId() == null ? saved.getOrderNo() : saved.getId());
        verify(mapper).insert(any(RepairOrder.class));
    }

    @Test
    void dispatchRequiresHandler() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.dispatch(1L, " ", "admin"));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("处理人不能为空"));
    }

    @Test
    void dispatchRejectsMissingOrder() {
        when(mapper.selectById(1L)).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.dispatch(1L, "李师傅", "admin"));
        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("工单不存在："));
    }

    @Test
    void dispatchRejectsNonPending() {
        RepairOrder o = order();
        o.setId(1L);
        o.setStatus(RepairOrder.ST_PROCESSING);
        o.setDeleted(0);
        when(mapper.selectById(1L)).thenReturn(o);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.dispatch(1L, "李师傅", "admin"));
        assertTrue(ex.getMessage().contains("仅待派单工单可派单"));
    }

    @Test
    void dispatchUpdatesOrder() {
        RepairOrder o = order();
        o.setId(1L);
        o.setStatus(RepairOrder.ST_PENDING);
        o.setDeleted(0);
        when(mapper.selectById(1L)).thenReturn(o);
        ArgumentCaptor<RepairOrder> captor = ArgumentCaptor.forClass(RepairOrder.class);
        when(mapper.updateById(captor.capture())).thenReturn(1);
        RepairOrder re = order();
        re.setId(1L);
        re.setStatus(RepairOrder.ST_PROCESSING);
        re.setHandler("李师傅");
        when(mapper.selectById(1L)).thenReturn(o, re);
        RepairOrder result = service.dispatch(1L, "李师傅", "admin");
        RepairOrder updated = captor.getValue();
        assertEquals(RepairOrder.ST_PROCESSING, updated.getStatus());
        assertEquals("李师傅", updated.getHandler());
        assertEquals("admin", updated.getDispatcher());
        assertNotNull(updated.getDispatchTime());
        assertEquals(RepairOrder.ST_PROCESSING, result.getStatus());
    }

    @Test
    void finishRejectsNonProcessing() {
        RepairOrder o = order();
        o.setId(1L);
        o.setStatus(RepairOrder.ST_PENDING);
        o.setDeleted(0);
        when(mapper.selectById(1L)).thenReturn(o);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.finish(1L, "已修复"));
        assertTrue(ex.getMessage().contains("仅处理中工单可完成"));
    }

    @Test
    void finishCompletesOrder() {
        RepairOrder o = order();
        o.setId(1L);
        o.setStatus(RepairOrder.ST_PROCESSING);
        o.setDeleted(0);
        when(mapper.selectById(1L)).thenReturn(o);
        ArgumentCaptor<RepairOrder> captor = ArgumentCaptor.forClass(RepairOrder.class);
        when(mapper.updateById(captor.capture())).thenReturn(1);
        RepairOrder re = order();
        re.setId(1L);
        re.setStatus(RepairOrder.ST_FINISHED);
        when(mapper.selectById(1L)).thenReturn(o, re);
        RepairOrder result = service.finish(1L, null);
        RepairOrder updated = captor.getValue();
        assertEquals(RepairOrder.ST_FINISHED, updated.getStatus());
        assertEquals("已处理", updated.getResult());
        assertNotNull(updated.getFinishTime());
        assertEquals(RepairOrder.ST_FINISHED, result.getStatus());
    }

    @Test
    void timelinessAggregatesDispatchAndFinish() {
        // 实码三查：① 派单聚合行 ② 完成聚合行（listMaps 两次，consecutive stubbing）③ 超48h 计数
        // （SQL 聚合已在桩内定稿：avg_d/avg_f 单位小时、within24 为 COUNT 原子）
        when(mapper.selectMaps(any())).thenReturn(
                List.of(Map.of("dispatched", 2L, "avg_d", new BigDecimal("2.5"))),
                List.of(Map.of("finished", 4L, "avg_f", new BigDecimal("8.0"), "within24", 3L)));
        when(mapper.selectCount(any())).thenReturn(1L);

        Map<String, Object> result = service.timeliness();

        assertEquals(2L, result.get("dispatchedCount"));
        assertEquals(0, new BigDecimal("2.5").compareTo((BigDecimal) result.get("avgDispatchHours")));
        assertEquals(4L, result.get("finishedCount"));
        assertEquals(0, new BigDecimal("8.0").compareTo((BigDecimal) result.get("avgFinishHours")));
        // within24Rate=3/4→75.0（divide 4 位 HALF_UP ×100 后 setScale(1)）
        assertEquals(0, new BigDecimal("75.0").compareTo((BigDecimal) result.get("within24Rate")));
        assertEquals(1L, result.get("over48Unfinished"));
    }
}
