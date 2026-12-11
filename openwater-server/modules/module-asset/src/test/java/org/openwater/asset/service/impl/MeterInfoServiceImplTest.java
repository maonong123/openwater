package org.openwater.asset.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.asset.dto.MeterChangeRequest;
import org.openwater.asset.dto.MeterSaveRequest;
import org.openwater.asset.dto.MeterUpdateRequest;
import org.openwater.asset.entity.MeterChange;
import org.openwater.asset.entity.MeterInfo;
import org.openwater.asset.mapper.MeterChangeMapper;
import org.openwater.asset.mapper.MeterInfoMapper;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.ResultCode;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MeterInfo 域 service 单测（plan §Task 6，10 case；port 基线=旧 water-data-center
 * MeterInfoServiceImpl；Mockito-only——禁 Redis/DB/HTTP；SecurityContext 用
 * ThreadLocal 注入后即清，operator 断言走 credentials="admin"）。
 */
@ExtendWith(MockitoExtension.class)
class MeterInfoServiceImplTest {

    @Mock
    private MeterInfoMapper meterInfoMapper;
    @Mock
    private MeterChangeMapper meterChangeMapper;
    @Captor
    private ArgumentCaptor<MeterInfo> meterCaptor;
    @Captor
    private ArgumentCaptor<MeterChange> changeCaptor;
    @Captor
    private ArgumentCaptor<LambdaQueryWrapper<MeterChange>> wrapperCaptor;

    private MeterInfoServiceImpl service;

    @BeforeAll
    static void initWrapperTableMeta() {
        // 渲染前置：裸 JUnit 环境无 MP 运行时，手工注入 MeterChange 表元数据（纯内存初始化，无 DB 连接）——
        // 使 getSqlSegment() 可在测试面展开，用于 changes 或条件口径的 Wrapper 断言
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, MeterChange.class);
    }

    @BeforeEach
    void setUp() {
        service = new MeterInfoServiceImpl(meterInfoMapper, meterChangeMapper);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(7L, "admin", List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static MeterInfo existingMeter() {
        MeterInfo m = new MeterInfo();
        m.setId(9L);
        m.setMeterNo("M20250009");
        m.setMeterModel("LXSG-25");
        m.setManufacturer("沧州仪表");
        m.setCaliber("DN15");
        m.setInstallDate(LocalDate.of(2024, 1, 1));
        m.setInstallAddress("1号楼水房");
        m.setCustomerNo("C20250009");
        m.setCompanyCode("GC01");
        m.setStatus(MeterInfo.ST_IN_USE);
        m.setRemark("旧备注");
        return m;
    }

    private static MeterChange changeRow(int type) {
        MeterChange c = new MeterChange();
        c.setChangeType(type);
        c.setOldMeterNo("M20250009");
        c.setNewMeterNo("M20260009");
        return c;
    }

    @Test
    @DisplayName("save: 表号已被占用 -> 409 拒并停笔")
    void saveRejectsDuplicateMeterNo409() {
        when(meterInfoMapper.selectCount(any())).thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveMeter(
                new MeterSaveRequest("M20260001", "LXSG-25", "沧州仪表", "DN15",
                        LocalDate.of(2026, 1, 1), "1号楼水房", "C20250001", "GC01", null)));

        assertEquals(ResultCode.DATA_ALREADY_EXISTS.getCode(), ex.getCode());
        assertEquals("表号已存在：M20260001", ex.getMessage());
        verify(meterInfoMapper, never()).insert(any(MeterInfo.class));
    }

    @Test
    @DisplayName("save: 新表号 -> insert 实体全字段平射 + status=在用(0)")
    void savePersistsNewMeter() {
        when(meterInfoMapper.selectCount(any())).thenReturn(0L);

        service.saveMeter(new MeterSaveRequest("M20260002", "LXSG-20", "宁波水表", "DN20",
                LocalDate.of(2026, 3, 1), "2号楼泵房", "C20250002", "GC02", "竣工新装"));

        verify(meterInfoMapper).insert(meterCaptor.capture());
        MeterInfo saved = meterCaptor.getValue();
        assertEquals("M20260002", saved.getMeterNo());
        assertEquals("LXSG-20", saved.getMeterModel());
        assertEquals("宁波水表", saved.getManufacturer());
        assertEquals("DN20", saved.getCaliber());
        assertEquals(LocalDate.of(2026, 3, 1), saved.getInstallDate());
        assertEquals("2号楼泵房", saved.getInstallAddress());
        assertEquals("C20250002", saved.getCustomerNo());
        assertEquals("GC02", saved.getCompanyCode());
        assertEquals("竣工新装", saved.getRemark());
        assertEquals(Integer.valueOf(MeterInfo.ST_IN_USE), saved.getStatus());
    }

    @Test
    @DisplayName("update: hasText/日期字段覆写 + null 字段保留库中值（Customer update 同语义）")
    void updateAppliesProvidedValues() {
        when(meterInfoMapper.selectById(9L)).thenReturn(existingMeter());
        when(meterInfoMapper.selectCount(any())).thenReturn(0L);

        service.updateMeter(new MeterUpdateRequest(9L, "M20260008", "LXSG-20", "宁波水表",
                null, null, "3号楼表井", null, null, null));

        verify(meterInfoMapper).updateById(meterCaptor.capture());
        MeterInfo saved = meterCaptor.getValue();
        assertEquals("M20260008", saved.getMeterNo());
        assertEquals("LXSG-20", saved.getMeterModel());
        assertEquals("宁波水表", saved.getManufacturer());
        // 品质字段口径（plan case 3：hasText + null 数值保留）
        assertEquals("DN15", saved.getCaliber());
        assertEquals(LocalDate.of(2024, 1, 1), saved.getInstallDate());
        assertEquals("3号楼表井", saved.getInstallAddress());
        assertEquals("C20250009", saved.getCustomerNo());
        assertEquals("GC01", saved.getCompanyCode());
        assertEquals("旧备注", saved.getRemark());
    }

    @Test
    @DisplayName("updateStatus: status=5 -> 400 值域拒；status=4 载实体落 updateById")
    void updateStatusValidated0to4() {
        MeterInfo existing = existingMeter();
        existing.setId(31L);
        when(meterInfoMapper.selectById(31L)).thenReturn(existing);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.updateStatus(31L, 5));

        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertEquals("状态值非法", ex.getMessage());
        verify(meterInfoMapper, never()).updateById(any(MeterInfo.class));

        service.updateStatus(31L, MeterInfo.ST_SCRAPPED);

        verify(meterInfoMapper).updateById(meterCaptor.capture());
        assertEquals(Integer.valueOf(MeterInfo.ST_SCRAPPED), meterCaptor.getValue().getStatus());
    }

    @Test
    @DisplayName("change 换表: 新表 copy 旧表字段+installDate=今天，旧表 status->已拆除(3)，记录 type=1+operator=admin")
    void changeMeterReplacesCopiesAndClosesOld() {
        MeterInfo old = existingMeter();
        when(meterInfoMapper.selectOne(any())).thenReturn(old);
        when(meterInfoMapper.selectCount(any())).thenReturn(0L);

        Map<String, Object> result = service.changeMeter(
                new MeterChangeRequest(MeterChange.TYPE_REPLACE, "M20250009", "M20260009", null, null, "旧表损坏"));

        // 三捕获①：新表 insert——copy 旧表字段 + installDate=今天 + 新表在用
        verify(meterInfoMapper).insert(meterCaptor.capture());
        MeterInfo created = meterCaptor.getValue();
        assertEquals("M20260009", created.getMeterNo());
        assertEquals("LXSG-25", created.getMeterModel());
        assertEquals("沧州仪表", created.getManufacturer());
        assertEquals("DN15", created.getCaliber());
        assertEquals("1号楼水房", created.getInstallAddress());
        assertEquals(LocalDate.now(), created.getInstallDate());
        assertEquals("C20250009", created.getCustomerNo());
        assertEquals("GC01", created.getCompanyCode());
        assertEquals(Integer.valueOf(MeterInfo.ST_IN_USE), created.getStatus());

        // 三捕获②：旧表 updateById——status->ST_REMOVED(3)
        verify(meterInfoMapper).updateById(meterCaptor.capture());
        MeterInfo updatedOld = meterCaptor.getValue();
        assertEquals(Long.valueOf(9L), updatedOld.getId());
        assertEquals(Integer.valueOf(MeterInfo.ST_REMOVED), updatedOld.getStatus());

        // 三捕获③：台账记录 insert——type=1 + operator=admin（credentials 侧取值）
        verify(meterChangeMapper).insert(changeCaptor.capture());
        MeterChange record = changeCaptor.getValue();
        assertEquals(Integer.valueOf(MeterChange.TYPE_REPLACE), record.getChangeType());
        assertEquals("M20250009", record.getOldMeterNo());
        assertEquals("M20260009", record.getNewMeterNo());
        assertEquals("C20250009", record.getCustomerNo());
        assertEquals("GC01", record.getCompanyCode());
        assertEquals("旧表损坏", record.getReason());
        assertEquals("admin", record.getOperator());

        // 返回体旧口径：old/new
        assertEquals("M20250009", result.get("old"));
        assertEquals("M20260009", result.get("new"));
    }

    @Test
    @DisplayName("change 维修: 旧表恢复在用(0)，不建新表，记录 type=2+operator=admin")
    void changeMeterRepairRestoresInUse() {
        MeterInfo old = existingMeter();
        old.setStatus(MeterInfo.ST_FAULT);
        when(meterInfoMapper.selectOne(any())).thenReturn(old);

        Map<String, Object> result = service.changeMeter(
                new MeterChangeRequest(MeterChange.TYPE_REPAIR, "M20250009", null, null, null, "校准完成"));

        verify(meterInfoMapper).updateById(meterCaptor.capture());
        assertEquals(Long.valueOf(9L), meterCaptor.getValue().getId());
        assertEquals(Integer.valueOf(MeterInfo.ST_IN_USE), meterCaptor.getValue().getStatus());
        verify(meterInfoMapper, never()).insert(any(MeterInfo.class));

        verify(meterChangeMapper).insert(changeCaptor.capture());
        assertEquals(Integer.valueOf(MeterChange.TYPE_REPAIR), changeCaptor.getValue().getChangeType());
        assertEquals("admin", changeCaptor.getValue().getOperator());

        assertEquals("M20250009", result.get("old"));
        assertNull(result.get("new"));
    }

    @Test
    @DisplayName("change 拆表: 旧表报废(4)，不建新表，记录 type=3+operator=admin")
    void changeMeterRemoveScrapsOld() {
        MeterInfo old = existingMeter();
        when(meterInfoMapper.selectOne(any())).thenReturn(old);

        Map<String, Object> result = service.changeMeter(
                new MeterChangeRequest(MeterChange.TYPE_REMOVE, "M20250009", null, null, null, "用户报拆"));

        verify(meterInfoMapper).updateById(meterCaptor.capture());
        assertEquals(Integer.valueOf(MeterInfo.ST_SCRAPPED), meterCaptor.getValue().getStatus());
        verify(meterInfoMapper, never()).insert(any(MeterInfo.class));

        verify(meterChangeMapper).insert(changeCaptor.capture());
        assertEquals(Integer.valueOf(MeterChange.TYPE_REMOVE), changeCaptor.getValue().getChangeType());
        assertEquals("admin", changeCaptor.getValue().getOperator());

        assertEquals("M20250009", result.get("old"));
        assertNull(result.get("new"));
    }

    @Test
    @DisplayName("change: 原表号不存在 -> 404 拒并全停笔")
    void changeMeterRejectsUnknownOldMeter404() {
        when(meterInfoMapper.selectOne(any())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.changeMeter(
                new MeterChangeRequest(MeterChange.TYPE_REPLACE, "M20259999", "M20269999", null, null, "换表")));

        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertEquals("原表不存在：M20259999", ex.getMessage());
        verify(meterInfoMapper, never()).insert(any(MeterInfo.class));
        verify(meterInfoMapper, never()).updateById(any(MeterInfo.class));
        verify(meterChangeMapper, never()).insert(any(MeterChange.class));
    }

    @Test
    @DisplayName("changes 分页: customerNo/meterNo 或条件口径——meterNo 入 Wrapper 并可单键查（任一键命中）；LIMIT 20 拆除")
    void changesQueriesByCustomerNo() {
        MeterChange row = changeRow(MeterChange.TYPE_REPLACE);
        Page<MeterChange> pageStub = new Page<>(1L, 20L);
        pageStub.setTotal(1L);
        pageStub.setRecords(List.of(row));
        when(meterChangeMapper.selectPage(any(), any())).thenReturn(pageStub);

        PageResult<MeterChange> byCustomer = service.changes("C20250009", null, 1, 20);
        PageResult<MeterChange> byMeter = service.changes(null, "M20260009", 1, 20);
        PageResult<MeterChange> byBoth = service.changes("C20250009", "M20260009", 1, 20);

        verify(meterChangeMapper, times(3)).selectPage(any(), wrapperCaptor.capture());
        List<LambdaQueryWrapper<MeterChange>> wrappers = wrapperCaptor.getAllValues();
        // Wrapper 渲染断言（表元数据 @BeforeAll 注入，纯内存组装 SQL 片段，无 DB 连接）：
        // ①仅 customer 键（无新旧表号列）；②仅 meter 键（old_meter_no OR new_meter_no）；③双键并协
        LambdaQueryWrapper<MeterChange> customerOnly = wrappers.get(0);
        assertTrue(customerOnly.getSqlSegment().contains("customer_no"));
        assertTrue(!customerOnly.getSqlSegment().contains("old_meter_no"));
        assertTrue(!customerOnly.getSqlSegment().contains("new_meter_no"));
        assertTrue(customerOnly.getParamNameValuePairs().containsValue("C20250009"));

        LambdaQueryWrapper<MeterChange> meterOnly = wrappers.get(1);
        assertTrue(meterOnly.getSqlSegment().contains("old_meter_no"));
        assertTrue(meterOnly.getSqlSegment().contains("new_meter_no"));
        assertTrue(meterOnly.getSqlSegment().contains("OR"));
        assertTrue(!meterOnly.getSqlSegment().contains("customer_no"));
        assertTrue(meterOnly.getParamNameValuePairs().containsValue("M20260009"));

        LambdaQueryWrapper<MeterChange> both = wrappers.get(2);
        assertTrue(both.getSqlSegment().contains("customer_no"));
        assertTrue(both.getSqlSegment().contains("old_meter_no"));
        assertTrue(both.getSqlSegment().contains("new_meter_no"));
        // P4-A3：LIMIT 20 硬截断拆除（分页由 selectPage 承担）
        assertTrue(!both.getSqlSegment().contains("LIMIT 20"));
        assertTrue(both.getParamNameValuePairs().containsValue("C20250009"));
        assertTrue(both.getParamNameValuePairs().containsValue("M20260009"));
        // 或条件口径实证：selectPage 在库端交 Wrapper，测试面以直通返回覆盖
        assertEquals(List.of(row), byCustomer.getRecords());
        assertEquals(List.of(row), byMeter.getRecords());
        assertEquals(List.of(row), byBoth.getRecords());
    }

    @Test
    @DisplayName("changes 分页: 默认参 1/20 与显式参透传；size clamp 1..100；total 正确回传")
    void changesPaginationParams() {
        MeterChange row = changeRow(MeterChange.TYPE_REPAIR);
        Page<MeterChange> pageStub = new Page<>(2L, 50L);
        pageStub.setTotal(27L);
        pageStub.setRecords(List.of(row));
        when(meterChangeMapper.selectPage(any(), any())).thenReturn(pageStub);

        // 显式参透传
        PageResult<MeterChange> explicit = service.changes(null, null, 2, 50);

        // size clamp：>100→100，<1→1
        service.changes(null, null, 1, 500);
        service.changes(null, null, 1, 0);

        ArgumentCaptor<Page<MeterChange>> pageCaptor = ArgumentCaptor.forClass(Page.class);
        verify(meterChangeMapper, times(3)).selectPage(pageCaptor.capture(), any());
        Page<MeterChange> first = pageCaptor.getAllValues().get(0);
        assertEquals(2L, first.getCurrent());
        assertEquals(50L, first.getSize());
        assertEquals(27L, explicit.getTotal());
        assertEquals(List.of(row), explicit.getRecords());

        Page<MeterChange> clampHigh = pageCaptor.getAllValues().get(1);
        Page<MeterChange> clampLow = pageCaptor.getAllValues().get(2);
        assertEquals(100L, clampHigh.getSize());
        assertEquals(1L, clampLow.getSize());
    }

    @Test
    @DisplayName("stats: GROUP BY 聚合行→全量/各状态计数/故障率 fault/(inUse+fault) key 面与数值")
    void statsReturnsCountsAndFaultRate() {
        // 现走单条 selectMaps(GROUP BY status) 聚合，桩返回各 status 分组计数行
        when(meterInfoMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("status_key", MeterInfo.ST_IN_USE, "cnt", 2L),
                Map.of("status_key", MeterInfo.ST_SUSPENDED, "cnt", 1L),
                Map.of("status_key", MeterInfo.ST_FAULT, "cnt", 1L),
                Map.of("status_key", MeterInfo.ST_REMOVED, "cnt", 1L),
                Map.of("status_key", MeterInfo.ST_SCRAPPED, "cnt", 1L)));

        Map<String, Object> stats = service.stats();

        // key 面（旧口径六状态键 + faultRate）
        assertTrue(stats.containsKey("total"));
        assertTrue(stats.containsKey("inUse"));
        assertTrue(stats.containsKey("suspended"));
        assertTrue(stats.containsKey("fault"));
        assertTrue(stats.containsKey("removed"));
        assertTrue(stats.containsKey("scrapped"));
        assertTrue(stats.containsKey("faultRate"));
        // 数值：total=6 inUse=2 suspended=1 fault=1 removed=1 scrapped=1；故障率=1/(2+1)=33.33%
        assertEquals(6L, stats.get("total"));
        assertEquals(2L, stats.get("inUse"));
        assertEquals(1L, stats.get("suspended"));
        assertEquals(1L, stats.get("fault"));
        assertEquals(1L, stats.get("removed"));
        assertEquals(1L, stats.get("scrapped"));
        assertEquals(new BigDecimal("33.33"), stats.get("faultRate"));
    }

    @Test
    @DisplayName("stats: status 为 null 的行归入 -1 组，不计入任意命名状态键")
    void statsNullStatusFallsIntoMinusOneBucket() {
        when(meterInfoMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("status_key", MeterInfo.ST_IN_USE, "cnt", 3L),
                Map.of("status_key", -1, "cnt", 1L)));

        Map<String, Object> stats = service.stats();

        assertEquals(4L, stats.get("total"));
        assertEquals(3L, stats.get("inUse"));
        // -1 组不落入任何命名状态键
        assertEquals(0L, stats.get("suspended"));
        assertEquals(0L, stats.get("fault"));
    }
}
