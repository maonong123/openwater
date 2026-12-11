package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.common.exception.BusinessException;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.openwater.ops.entity.Alarm;
import org.openwater.ops.mapper.AlarmMapper;
import org.openwater.ops.service.OpsRoleService;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.entity.ReconcileRecord;
import org.openwater.payment.mapper.IcCardMapper;
import org.openwater.payment.mapper.ReconcileRecordMapper;
import org.openwater.system.entity.SysUser;
import org.openwater.system.mapper.SysUserMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

/**
 * AlarmServiceImpl 单测（12 @Test——plan Task 4 内联块实数 12，标题散文「13」以块为准，备案）。
 * 全新增——旧仓 ops 域无测试。
 * 实测备案（spec §9 授权）：MP 3.5.7 ServiceImpl.getEntityClass() 懒解析需真 MybatisMapperProxy，
 * Mockito 纯 mock 必抛 MybatisPlusException——@BeforeEach 直注 entityClass 绕开（T4/T5 先例）。
 *
 * <p>实跑备案（plan Step 3 备注 ①②授权，javap 证 BaseMapper 3.5.7）：
 * ① BaseMapper 为 insert(T)/insert(Collection&lt;T&gt;) 双重载，无两参 insert——plan 块
 * verify(...).insert(captor.capture(), any()) 非合法签名、裸 any() 二义；捕捉点按 plan 备注②
 * 挪到 saveBatch spy（ServiceImpl.saveBatch 走 sqlSession 批量，mapper.insert 永不触达；
 * metering C10 先例同款），never 断言用 typed any(Alarm.class)
 * （五度先例 a714508/c2ba426/61a77ff/aed89dd）；List 泛型 captor 用 @Captor 字段
 * （forClass(List.class) 原始泛型不兼容 List&lt;Alarm&gt;，metering recordsCaptor 同款）。
 * ② 旧源 scan() 返回 Map&lt;类型名,新增数&gt;（无 "total" 键）——plan 块 getOrDefault("total")
 * 断言与旧源键名冲突，按 T4 指令「统计键名」以旧源真值键名断言。
 * ③ 账单逾期 30 天阈值由 SQL lt(generate_time) 下推，Mockito 内存桩无 SQL 语义——桩仅含
 * 逾期行；阈值本体由 Gate 冒烟/DB 层验证（spec §9 R-O1 同类口径）。
 * ④ handle 走 IService.updateById（非 update(entity,wrapper)），plan 块 update 桩无对应
 * 调用点（StrictStubs 必报 UnnecessaryStubbing）——改桩 updateById；listForExport 空 handler
 * 记录使 enrichHandlerRole 早退，同因删除 sysUser/role 两桩。
 */
@ExtendWith(MockitoExtension.class)
class AlarmServiceImplTest {

    @Mock MeterReadRecordMapper meterReadRecordMapper;
    @Mock BillMapper billMapper;
    @Mock ReconcileRecordMapper reconcileRecordMapper;
    @Mock IcCardMapper icCardMapper;
    @Mock SysUserMapper sysUserMapper;
    @Mock OpsRoleService opsRoleService;
    @Mock AlarmMapper alarmMapper;
    @InjectMocks AlarmServiceImpl service;

    @Captor
    private ArgumentCaptor<List<Alarm>> alarmListCaptor;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Alarm.class);
    }

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "entityClass", Alarm.class);
        ReflectionTestUtils.setField(service, "baseMapper", alarmMapper);
    }

    private MeterReadRecord mrr(Long id, Integer status) {
        MeterReadRecord r = new MeterReadRecord();
        r.setId(id);
        r.setStatus(status);
        r.setCustomerNo("C-1");
        r.setCustomerName("张三");
        r.setMeterNo("M-1");
        r.setUsageAmount(new BigDecimal("296"));
        return r;
    }

    // ---------- scan：四 collector + uk_type_biz 防重 ----------

    @Test
    void scanCreatesMeterAnomalyAlarm() {
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of(mrr(11L, MeterReadRecord.STATUS_ABNORMAL)));
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of());
        when(icCardMapper.selectList(any())).thenReturn(List.of());
        when(alarmMapper.selectList(any())).thenReturn(List.of());

        AlarmServiceImpl spy = Mockito.spy(service);
        doReturn(true).when(spy).saveBatch(anyCollection());
        Map<String, Object> created = spy.scan();

        verify(spy).saveBatch(alarmListCaptor.capture());
        Alarm a = alarmListCaptor.getValue().get(0);
        assertEquals(Alarm.TYPE_METER_ANOMALY, a.getAlarmType());
        assertEquals("MR:11", a.getBizNo());
        assertEquals(0, a.getStatus());
        assertNotNull(a.getTitle());
        assertTrue(a.getContent().contains("M-1"));
        // 备案（T4 指令「统计键名」）：旧源 scan() 键=类型名（无 total 键），以旧源真值断言
        assertEquals(1, created.get(Alarm.TYPE_METER_ANOMALY));
    }

    @Test
    void scanSkipsExistingBizNo() {
        Alarm existed = new Alarm();
        existed.setAlarmType(Alarm.TYPE_METER_ANOMALY);
        existed.setBizNo("MR:11");
        when(alarmMapper.selectList(any())).thenReturn(List.of(existed));
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of(mrr(11L, MeterReadRecord.STATUS_ABNORMAL)));
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of());
        when(icCardMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> created = service.scan();

        // 备案：BaseMapper 3.5.7 无两参 insert——plan 块 insert(any(),any()) 以 typed any 收敛
        verify(alarmMapper, never()).insert(any(Alarm.class));
        // 备案（T4 指令「统计键名」）：旧源键=类型名；被跳过项计 0
        assertEquals(0, created.get(Alarm.TYPE_METER_ANOMALY));
    }

    @Test
    void scanBillOverdueOnlyBeyond30Days() {
        Bill old = new Bill();
        old.setId(21L);
        old.setBillNo("BILL-OLD");
        old.setCustomerNo("C-2");
        old.setCustomerName("李四");
        old.setStatus(0);
        old.setGenerateTime(LocalDateTime.now().minusDays(40));
        // 备案（T4 指令）：30 天阈值由 SQL lt(generate_time, now-30d) 下推，Mockito 内存桩无
        // SQL 语义——旧源真值下 fresh 行不该出现在结果集，故桩仅含逾期行；阈值本体由
        // Gate 冒烟/DB 层验证
        when(billMapper.selectList(any())).thenReturn(List.of(old));
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of());
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of());
        when(icCardMapper.selectList(any())).thenReturn(List.of());
        when(alarmMapper.selectList(any())).thenReturn(List.of());

        AlarmServiceImpl spy = Mockito.spy(service);
        doReturn(true).when(spy).saveBatch(anyCollection());
        spy.scan();

        verify(spy).saveBatch(alarmListCaptor.capture());
        assertEquals(1, alarmListCaptor.getValue().size());
        assertEquals(Alarm.TYPE_BILL_OVERDUE, alarmListCaptor.getValue().get(0).getAlarmType());
        assertEquals("BILL:BILL-OLD", alarmListCaptor.getValue().get(0).getBizNo());
    }

    @Test
    void scanReconcileDiffLevelCritical() {
        ReconcileRecord rc = new ReconcileRecord();
        rc.setId(31L);
        rc.setBillNo("BILL-1");
        rc.setPaymentNo("PAY-1");
        rc.setCustomerNo("C-1");
        rc.setCompanyCode("HQ001");
        rc.setBillAmount(new BigDecimal("100"));
        rc.setPaidAmount(new BigDecimal("90"));
        rc.setStatus(ReconcileRecord.STATUS_MISMATCH);
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of(rc));
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of());
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(icCardMapper.selectList(any())).thenReturn(List.of());
        when(alarmMapper.selectList(any())).thenReturn(List.of());

        AlarmServiceImpl spy = Mockito.spy(service);
        doReturn(true).when(spy).saveBatch(anyCollection());
        spy.scan();

        verify(spy).saveBatch(alarmListCaptor.capture());
        Alarm a = alarmListCaptor.getValue().get(0);
        assertEquals(Alarm.TYPE_RECONCILE_DIFF, a.getAlarmType());
        assertEquals(Alarm.LEVEL_CRITICAL, a.getLevel());
        assertEquals("RC:31", a.getBizNo());
    }

    @Test
    void scanIcLowBalanceLevelInfo() {
        IcCard card = new IcCard();
        card.setId(41L);
        card.setCardNo("CARD-1");
        card.setCustomerNo("C-1");
        card.setCompanyCode("HQ001");
        card.setBalance(new BigDecimal("5.00"));
        card.setStatus(IcCard.STATUS_NORMAL);
        when(icCardMapper.selectList(any())).thenReturn(List.of(card));
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of());
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of());
        when(alarmMapper.selectList(any())).thenReturn(List.of());

        AlarmServiceImpl spy = Mockito.spy(service);
        doReturn(true).when(spy).saveBatch(anyCollection());
        spy.scan();

        verify(spy).saveBatch(alarmListCaptor.capture());
        Alarm a = alarmListCaptor.getValue().get(0);
        assertEquals(Alarm.TYPE_IC_LOW_BALANCE, a.getAlarmType());
        assertEquals(Alarm.LEVEL_INFO, a.getLevel());
        assertEquals("IC:CARD-1", a.getBizNo());
    }

    @Test
    void scanAllEmptyReturnsZeroCreated() {
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of());
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of());
        when(icCardMapper.selectList(any())).thenReturn(List.of());
        when(alarmMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> created = service.scan();

        // 备案：BaseMapper 3.5.7 无两参 insert——plan 块 insert(any(),any()) 以 typed any 收敛
        verify(alarmMapper, never()).insert(any(Alarm.class));
        // 备案（T4 指令「统计键名」）：旧源键=四类型名，空域四键全 0
        assertEquals(4, created.size());
        assertEquals(0, created.get(Alarm.TYPE_METER_ANOMALY));
        assertEquals(0, created.get(Alarm.TYPE_BILL_OVERDUE));
        assertEquals(0, created.get(Alarm.TYPE_RECONCILE_DIFF));
        assertEquals(0, created.get(Alarm.TYPE_IC_LOW_BALANCE));
    }

    // ---------- page / stats / timeliness ----------

    @Test
    void pageFillsHandlerRole() {
        Alarm row = new Alarm();
        row.setId(1L);
        row.setHandler("admin");
        when(alarmMapper.selectPage(any(Page.class), any())).thenReturn(new Page<Alarm>(1, 10).setRecords(List.of(row)).setTotal(1));
        SysUser u = new SysUser();
        u.setId(5001L);
        u.setUsername("admin");
        when(sysUserMapper.selectList(any())).thenReturn(List.of(u));
        when(opsRoleService.roleNamesByUserIds(any())).thenReturn(Map.of(5001L, "超级管理员"));

        service.page(1, 10, null, null, null);

        assertEquals("超级管理员", row.getHandlerRole());
    }

    @Test
    void unhandledStatsCountsByType() {
        // 现实现合并为一条 GROUP BY alarm_type 聚合（status=0），桩返回未处理分组计数行；
        // total = 各组累加，缺失类型补 0
        when(alarmMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("alarm_type", Alarm.TYPE_METER_ANOMALY, "cnt", 2L),
                Map.of("alarm_type", Alarm.TYPE_BILL_OVERDUE, "cnt", 3L)));

        Map<String, Object> stats = service.unhandledStats();
        assertEquals(5L, stats.get("total"));
        // 备案（spec §8 四键）：byType 键=四类型名，缺失类型补 0
        @SuppressWarnings("unchecked")
        Map<String, Long> byType = (Map<String, Long>) stats.get("byType");
        assertEquals(2L, byType.get(Alarm.TYPE_METER_ANOMALY));
        assertEquals(3L, byType.get(Alarm.TYPE_BILL_OVERDUE));
        assertEquals(0L, byType.get(Alarm.TYPE_RECONCILE_DIFF));
        assertEquals(0L, byType.get(Alarm.TYPE_IC_LOW_BALANCE));
    }

    @Test
    void timelinessAggregatesViaSelectMaps() {
        Map<String, Object> row = new HashMap<>();
        row.put("avg_h", new BigDecimal("12.5"));
        row.put("within24", 3L);
        row.put("over48", 2L);
        when(alarmMapper.selectMaps(any())).thenReturn(List.of(row, Map.of("level", 3, "cnt", 2L)));

        Map<String, Object> result = service.timeliness();

        assertNotNull(result);
        // 备案（T4 指令）：段①首行无 handled 键→0→within24Rate null；段③两行只命中 level=3，
        // byLevel 仍三级别补齐（旧源循环 {3,2,1}）
        assertEquals(0L, result.get("handledCount"));
        assertNull(result.get("within24Rate"));
        assertEquals(3, ((List<?>) result.get("byLevel")).size());
    }

    // ---------- handle ----------

    @Test
    void handleMarksProcessedAndFillsOperator() {
        Alarm existed = new Alarm();
        existed.setId(1L);
        existed.setStatus(0);
        when(alarmMapper.selectById(1L)).thenReturn(existed);
        // 备案（plan Step 3 备注①）：impl 走 IService.updateById（非 update(entity,wrapper)），
        // plan 块 update 桩无调用点（StrictStubs 必炸）——改桩 updateById；plan 块 selectById
        // 双桩收敛单桩（旧源 handle 语义：局部 update 后原对象回填返回）
        when(alarmMapper.updateById(any(Alarm.class))).thenReturn(1);

        Alarm result = service.handle(1L, "已复核", "admin");

        ArgumentCaptor<Alarm> captor = ArgumentCaptor.forClass(Alarm.class);
        verify(alarmMapper).updateById(captor.capture());
        assertEquals(1, captor.getValue().getStatus());
        assertEquals("admin", captor.getValue().getHandler());
        assertEquals("已复核", captor.getValue().getHandleRemark());
        assertNotNull(captor.getValue().getHandleTime());
        assertNotNull(result);
    }

    @Test
    void handleThrowsWhenNotFound() {
        when(alarmMapper.selectById(9L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.handle(9L, "x", "admin"));
        assertEquals(404, ex.getCode());
        assertTrue(ex.getMessage().contains("报警记录不存在：9"));
    }

    // ---------- listForExport ----------

    @Test
    void listForExportReturnsRecords() {
        when(alarmMapper.selectPage(any(Page.class), any())).thenReturn(new Page<Alarm>(1, 50000).setRecords(List.of(new Alarm(), new Alarm())).setTotal(2));
        // 备案：空 handler 记录 → enrichHandlerRole 早退，plan 块 sysUser/role 两桩无调用点
        // （StrictStubs 必炸）——删除

        List<Alarm> rows = service.listForExport(null, null, null);

        assertEquals(2, rows.size());
    }

    @Test
    void listForExportCapsPageSizeAt50000() {
        // 导出上限治理：page size 必须等于 EXPORT_MAX_ROWS，不能出现硬编码 100000
        when(alarmMapper.selectPage(any(Page.class), any())).thenReturn(new Page<Alarm>(1, 50000));

        service.listForExport(null, null, null);

        ArgumentCaptor<Page<Alarm>> pageCaptor = ArgumentCaptor.forClass(Page.class);
        verify(alarmMapper).selectPage(pageCaptor.capture(), any());
        assertEquals(50_000, pageCaptor.getValue().getSize());
    }
}
