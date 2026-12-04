package org.openwater.metering.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.ResultCode;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.excel.MeterExcelVO;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MeterRead 域 service 单测（plan §Task 4，12 case；port 基线=旧 water-service-meter
 * MeterReadServiceImpl；Mockito-only——禁 Redis/DB/HTTP；TableInfoHelper 纯内存=Step 1 先例；
 * 构造器注入=CustomerApplyServiceImplTest 先例）。
 */
@ExtendWith(MockitoExtension.class)
class MeterReadServiceImplTest {

    @Mock
    private MeterReadRecordMapper mapper;
    @Captor
    private ArgumentCaptor<MeterReadRecord> recordCaptor;
    @Captor
    private ArgumentCaptor<List<MeterReadRecord>> recordsCaptor;

    private MeterReadServiceImpl service;

    @BeforeAll
    static void initTableMeta() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                MeterReadRecord.class);
    }

    @BeforeEach
    void setUp() {
        service = new MeterReadServiceImpl(mapper);
        // 陷阱预防（spec §9「按实际陷阱现场选用并留预防案」）：MP 3.5.7 的 ServiceImpl
        // .getEntityClass() 懒解析需从 baseMapper 解包真 MybatisMapperProxy
        // （MybatisUtils.getMybatisMapperProxy），Mockito 纯 mock 无此 Proxy 必抛
        // MybatisPlusException；懒字段直注 entityClass 后 lambdaQuery() 链沿
        // Wrappers.lambdaQuery(Class) 纯内存构造，SFunction 列解仍依 @BeforeAll
        // initTableInfo 元数据桩（MeterInfoServiceImplTest 同款先例）。
        ReflectionTestUtils.setField(service, "entityClass", MeterReadRecord.class);
    }

    private static MeterReadRecord record(String customerNo, String meterNo, String readTime,
                                          Integer last, Integer current) {
        MeterReadRecord r = new MeterReadRecord();
        r.setCustomerNo(customerNo);
        r.setMeterNo(meterNo);
        if (readTime != null) r.setReadTime(LocalDateTime.parse(readTime));
        if (last != null) r.setLastRead(BigDecimal.valueOf(last));
        if (current != null) r.setCurrentRead(BigDecimal.valueOf(current));
        return r;
    }

    /* ---- C1 幂等键缺失（customerNo/meterNo/readTime 三分支 + null record）---- */
    @Test
    @DisplayName("submit 幂等键缺失→1101 逐字消息（customerNo 分支）")
    void submit_idempotentKeyMissing_customerNo() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submitMeterRead(record(null, "M1", "2026-10-18T09:00:00", 0, 10)));
        assertEquals(ResultCode.METER_READ_FAILED.getCode(), ex.getCode());
        assertEquals("抄表幂等键缺失：用户编号/表号/抄表时间不能为空", ex.getMessage());
    }

    @Test
    @DisplayName("submit 幂等键缺失→meterNo 空白分支")
    void submit_idempotentKeyMissing_meterNo() {
        MeterReadRecord r = record("C1", " ", "2026-10-18T09:00:00", 0, 10);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.submitMeterRead(r));
        assertEquals(ResultCode.METER_READ_FAILED.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("submit 幂等键缺失→readTime null 分支")
    void submit_idempotentKeyMissing_readTime() {
        MeterReadRecord r = record("C1", "M1", null, 0, 10);
        assertThrows(BusinessException.class, () -> service.submitMeterRead(r));
    }

    /* ---- C2 自然键重放：命中即返回 existing，全程不 insert ---- */
    @Test
    @DisplayName("submit 幂等重放→返回自然键已存在行且不写库")
    void submit_idempotentReplay_returnsExisting() {
        MeterReadRecord existing = record("C1", "M1", "2026-10-18T09:00:00", 10, 12);
        existing.setId(501L);
        when(mapper.selectOne(any())).thenReturn(existing);

        MeterReadRecord out = service.submitMeterRead(
                record("C1", "M1", "2026-10-18T09:00:00", null, null));

        assertSame(existing, out);
        verify(mapper, never()).insert(any(MeterReadRecord.class));
    }

    /* ---- C3 读数缺失 ---- */
    @Test
    @DisplayName("submit 读数为 null→1101「读数不能为空」（自然键未命中后）")
    void submit_missingReads() {
        when(mapper.selectOne(any())).thenReturn(null);
        MeterReadRecord r = record("C1", "M1", "2026-10-18T09:00:00", null, null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.submitMeterRead(r));
        assertEquals("读数不能为空", ex.getMessage());
    }

    /* ---- C4 D-M6 倒挂红线 ---- */
    @Test
    @DisplayName("submit 倒挂→1101「本次读数不能小于上次读数」")
    void submit_invertedReads() {
        when(mapper.selectOne(any())).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submitMeterRead(record("C1", "M1", "2026-10-18T09:00:00", 100, 99)));
        assertEquals(ResultCode.METER_READ_FAILED.getCode(), ex.getCode());
        assertEquals("本次读数不能小于上次读数", ex.getMessage());
    }

    /* ---- C5 正常提交：usage=差值 + status 补 0 ---- */
    @Test
    @DisplayName("submit 正常→usage 计算+status 默认 0")
    void submit_normalUsageAndDefaultStatus() {
        when(mapper.selectOne(any())).thenReturn(null);
        MeterReadRecord r = record("C1", "M1", "2026-10-18T09:00:00", 1100, 1220);

        MeterReadRecord out = service.submitMeterRead(r);

        assertEquals(0, new BigDecimal("120.00").compareTo(out.getUsageAmount()));
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_PENDING), out.getStatus());
        verify(mapper).insert(any(MeterReadRecord.class));
    }

    /* ---- C6 异常检测三闸：闸 1 历史不足 3 条 ---- */
    @Test
    @DisplayName("submit 异常检测闸1：历史 <3 条→不触发异常")
    void submit_anomalyGate_historyUnder3() {
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.selectCount(any())).thenReturn(2L);
        MeterReadRecord out = service.submitMeterRead(
                record("C1", "M1", "2026-10-18T09:00:00", 100, 150));
        assertEquals(0, new BigDecimal("50.00").compareTo(out.getUsageAmount()));
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_PENDING), out.getStatus());
    }

    /* ---- C7 异常检测闸 2：usage ≤10 吨 ---- */
    @Test
    @DisplayName("submit 异常检测闸2：≤10 吨→不触发异常")
    void submit_anomalyGate_usageNotHuge() {
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.selectCount(any())).thenReturn(5L);
        MeterReadRecord out = service.submitMeterRead(
                record("C1", "M1", "2026-10-18T09:00:00", 100, 108));
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_PENDING), out.getStatus());
    }

    /* ---- C8 闸 3 全触发：usage>均值×3 → status=2 ---- */
    @Test
    @DisplayName("submit 异常检测→三闸全过触发 status=2（近 20 条均值口径）")
    void submit_anomalyFlagged() {
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.selectCount(any())).thenReturn(3L);
        MeterReadRecord h1 = record("C1", "M1", "2026-10-17T09:00:00", 0, 100);
        h1.setUsageAmount(new BigDecimal("100.00"));
        MeterReadRecord h2 = record("C1", "M1", "2026-10-16T09:00:00", 0, 100);
        h2.setUsageAmount(new BigDecimal("100.00"));
        MeterReadRecord h3 = record("C1", "M1", "2026-10-15T09:00:00", 0, 100);
        h3.setUsageAmount(new BigDecimal("100.00"));
        when(mapper.selectList(any())).thenReturn(List.of(h1, h2, h3));

        MeterReadRecord out = service.submitMeterRead(
                record("C1", "M1", "2026-10-18T09:00:00", 100, 500));

        assertEquals(0, new BigDecimal("400.00").compareTo(out.getUsageAmount()));
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_ABNORMAL), out.getStatus());
    }

    /* ---- C9 并发撞 uk：DOI → 回查命中返 existing / 回查仍空 →「抄表保存失败」 ---- */
    @Test
    @DisplayName("submit 并发撞 uk→回查自然键命中返回 existing（幂等兜底）")
    void submit_ukCollision_replaysExisting() {
        MeterReadRecord existing = record("C1", "M1", "2026-10-18T09:00:00", 0, 30);
        existing.setId(502L);
        when(mapper.selectOne(any())).thenReturn(null, existing);
        when(mapper.insert(any(MeterReadRecord.class)))
                .thenThrow(new DataIntegrityViolationException("uk_meter_natural"));

        MeterReadRecord out = service.submitMeterRead(
                record("C1", "M1", "2026-10-18T09:00:00", 0, 30));

        assertSame(existing, out);
    }

    @Test
    @DisplayName("submit 并发撞 uk→回查仍空→1101「抄表保存失败」")
    void submit_ukCollision_stillMissing_throws() {
        when(mapper.selectOne(any())).thenReturn(null, null);
        when(mapper.insert(any(MeterReadRecord.class)))
                .thenThrow(new DataIntegrityViolationException("uk_meter_natural"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submitMeterRead(record("C1", "M1", "2026-10-18T09:00:00", 0, 30)));
        assertEquals("抄表保存失败", ex.getMessage());
    }

    /* ---- C10 import 补位：空→0；status/usage 补齐+saveBatch 计数 ---- */
    @Test
    @DisplayName("import 空表→0 且不落库")
    void import_emptyReturnsZero() {
        assertEquals(0, service.importFromExcel(List.of()));
        verify(mapper, never()).insert(any(MeterReadRecord.class));
    }

    @Test
    @DisplayName("import 补 status/usage 差值并 saveBatch（spy 计数）")
    void import_fillsAndSaves() {
        MeterExcelVO vo = new MeterExcelVO();
        vo.setCustomerNo("C1");
        vo.setMeterNo("M1");
        vo.setLastRead(BigDecimal.valueOf(10));
        vo.setCurrentRead(BigDecimal.valueOf(16));
        MeterExcelVO voComplete = new MeterExcelVO();
        voComplete.setUsageAmount(BigDecimal.ONE);

        MeterReadServiceImpl spy = Mockito.spy(service);
        doReturn(true).when(spy).saveBatch(anyCollection());

        int n = spy.importFromExcel(List.of(vo, voComplete));

        assertEquals(2, n);
        verify(spy).saveBatch(recordsCaptor.capture());
        List<MeterReadRecord> saved = recordsCaptor.getValue();
        assertEquals(0, new BigDecimal("6.00").compareTo(saved.get(0).getUsageAmount()));
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_PENDING), saved.get(0).getStatus());
        assertEquals(0, BigDecimal.ONE.compareTo(saved.get(1).getUsageAmount()));
    }

    /* ---- C11 listForExport 映射 ---- */
    @Test
    @DisplayName("listForExport 全量拷贝 8 列")
    void listForExportMaps() {
        MeterReadRecord entity = record("C1", "M1", "2026-10-18T09:00:00", 0, 20);
        entity.setCompanyCode("HQ001");
        entity.setCustomerName("张三");
        entity.setUsageAmount(new BigDecimal("20.00"));
        entity.setReadType("manual");
        when(mapper.selectPage(any(Page.class), any())).thenAnswer(inv -> {
            Page<MeterReadRecord> p = inv.getArgument(0);
            p.setRecords(List.of(entity));
            p.setTotal(1);
            return p;
        });

        List<MeterExcelVO> vos = service.listForExport();

        assertEquals(1, vos.size());
        assertEquals("C1", vos.get(0).getCustomerNo());
        assertEquals("张三", vos.get(0).getCustomerName());
        assertEquals("HQ001", vos.get(0).getCompanyCode());
        assertEquals("M1", vos.get(0).getMeterNo());
    }

    /* ---- C11b listForExport 上限 ---- */
    @Test
    @DisplayName("listForExport page size 上限 50000，不再走无界 .list()")
    void listForExportCapsPageSize() {
        when(mapper.selectPage(any(Page.class), any())).thenReturn(new Page<MeterReadRecord>(1, 50000));

        service.listForExport();

        ArgumentCaptor<Page<MeterReadRecord>> pageCaptor = ArgumentCaptor.forClass(Page.class);
        verify(mapper).selectPage(pageCaptor.capture(), any());
        assertEquals(50_000, pageCaptor.getValue().getSize());
    }

    /* ---- C12 page 分页透传 ---- */
    @Test
    @DisplayName("page→PageResult.of(total,current,size,records)")
    void pageDelegates() {
        when(mapper.selectPage(any(Page.class), any())).thenAnswer(inv -> {
            Page<MeterReadRecord> p = inv.getArgument(0);
            p.setTotal(3);
            p.setRecords(List.of(record("C1", "M1", "2026-10-18T09:00:00", 0, 20)));
            return p;
        });

        PageResult<MeterReadRecord> out = service.page(2, 10, "HQ001", 0);

        assertEquals(3, out.getTotal());
        assertEquals(2, out.getCurrent());
        assertEquals(10, out.getSize());
        assertEquals(1, out.getRecords().size());
    }

    /* ---- C13 markNormal 三分支 ---- */
    @Test
    @DisplayName("markNormal 记录不存在→404「抄表记录不存在」")
    void markNormal_notFound() {
        when(mapper.selectById(9L)).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.markNormal(9L));
        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertEquals("抄表记录不存在", ex.getMessage());
    }

    @Test
    @DisplayName("markNormal 仅异常记录可标→非 2 抛 1101")
    void markNormal_onlyAbnormal() {
        MeterReadRecord r = record("C1", "M1", "2026-10-18T09:00:00", 0, 20);
        r.setStatus(MeterReadRecord.STATUS_PENDING);
        when(mapper.selectById(9L)).thenReturn(r);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.markNormal(9L));
        assertEquals(ResultCode.METER_READ_FAILED.getCode(), ex.getCode());
        assertEquals("仅异常记录可标记", ex.getMessage());
    }

    @Test
    @DisplayName("markNormal status 2→置 0 成功 true")
    void markNormal_success() {
        MeterReadRecord abnormal = record("C1", "M1", "2026-10-18T09:00:00", 0, 500);
        abnormal.setId(9L);
        abnormal.setStatus(MeterReadRecord.STATUS_ABNORMAL);
        when(mapper.selectById(9L)).thenReturn(abnormal);
        when(mapper.updateById(any(MeterReadRecord.class))).thenReturn(1);

        assertEquals(true, service.markNormal(9L));

        verify(mapper).updateById(recordCaptor.capture());
        assertEquals(9L, recordCaptor.getValue().getId());
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_PENDING), recordCaptor.getValue().getStatus());
    }
}
