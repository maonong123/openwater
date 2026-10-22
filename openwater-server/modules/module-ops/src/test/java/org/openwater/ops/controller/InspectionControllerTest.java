package org.openwater.ops.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.ops.entity.Inspection;
// 备案（plan Task 6 Step 1 块 import 遗漏 RepairOrder——块内 new RepairOrder()/RepairOrder.TYPE_REPAIR
// 无对应 import，编译真值冲突最小补，先例 446d8ce T5 同款补法）
import org.openwater.ops.entity.RepairOrder;
import org.openwater.ops.mapper.InspectionMapper;
import org.openwater.ops.service.RepairOrderService;
// 备案（plan ◆ 指令）：块 import 的 org.openwater.security.SecurityContextHelper/Token 在盘上不存在
// （starter-security 无此类）——按 ◆「复制同款内嵌实现，不新建公共类」落文末内嵌
// SecurityContextHolderSetup 静态工具（principal=userId/credentials=username，
// JwtAuthenticationFilter 装配同款），调用点 login/clear 逐字保留。
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
// 备案：连续双桩 re-select 快照需 LocalDateTime（块未 import，最小补）
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 巡检端点直测（controller 内联逻辑保真形态，D-O10）。
 *
 * <p>备案（plan ◆ 指令，块与真值冲突最小修正）：
 * ① SecurityContext 辅助=文末内嵌 SecurityContextHolderSetup（见 import 处备案①）。
 * ② mustGet 判 {@code deleted == 1} 为 Integer 拆箱——桩实体显式 setDeleted(0)
 * （T5 dispatchRejectsNonPending 先例同款）；report-abnormal 的
 * {@code Inspection.ST_ABNORMAL == status} 同为拆箱（DDL status NOT NULL DEFAULT 0，
 * 运行真值恒非空）——桩补 setStatus(ST_PENDING) 对齐 DB 行真值（同族备案）。
 * ③ finish/report-abnormal 旧源语义=updateById 局部更新后 re-select 返回——单桩 selectById
 * 恒回同对象（ST_PENDING）与块断言冲突，按 T5 dispatchUpdatesOrder/finishCompletesOrder 先例
 * 连续双桩 + updateById captor 断言更新内容（旧源逻辑真值：ST_FINISHED/兜底「巡检无异常」/
 * finishTime、ST_ABNORMAL/orderNo 回填）；Result 返回体 .getData() 解包
 * （差异表#6 证 Result 包裹保留，旧源 truth 同款）。
 */
class InspectionControllerTest {

    private static InspectionController controller;
    private static InspectionMapper inspectionMapper;
    private static RepairOrderService repairOrderService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Inspection.class);
    }

    @BeforeEach
    void setUp() {
        inspectionMapper = mock(InspectionMapper.class);
        repairOrderService = mock(RepairOrderService.class);
        controller = new InspectionController(inspectionMapper, repairOrderService);
        SecurityContextHolderSetup.login(7L, "admin");
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    void createRequiresTypeAndAddress() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.create(new Inspection()));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertEquals("巡检类型与位置不能为空", ex.getMessage());
        verify(inspectionMapper, never()).insert(any(Inspection.class));
    }

    @Test
    void createGeneratesInspectNoAndDefaultsPlanDate() {
        Inspection in = new Inspection();
        in.setInspectType(1);
        in.setAddress("城东管网段");
        when(inspectionMapper.insert(any(Inspection.class))).thenReturn(1);

        controller.create(in);

        ArgumentCaptor<Inspection> captor = ArgumentCaptor.forClass(Inspection.class);
        verify(inspectionMapper).insert(captor.capture());
        Inspection saved = captor.getValue();
        assertTrue(saved.getInspectNo().startsWith("INS-"));
        assertEquals(Inspection.ST_PENDING, saved.getStatus());
        assertEquals(LocalDate.now(), saved.getPlanDate());
        // 差异#5 create 调用点 currentOperator 适配：body inspector 空时回填 credentials（「系统」回退）
        assertEquals("admin", saved.getInspector());
    }

    @Test
    void finishMarksCompletedWithDefaultResult() {
        Inspection db = new Inspection();
        db.setId(3L);
        db.setStatus(Inspection.ST_PENDING);
        db.setDeleted(0); // 备案②
        Inspection done = new Inspection();
        done.setId(3L);
        done.setStatus(Inspection.ST_FINISHED);
        done.setResult("巡检无异常");
        done.setFinishTime(LocalDateTime.now());
        ArgumentCaptor<Inspection> captor = ArgumentCaptor.forClass(Inspection.class);
        when(inspectionMapper.selectById(3L)).thenReturn(db, done); // 备案③ 连续双桩
        when(inspectionMapper.updateById(captor.capture())).thenReturn(1);

        Inspection result = controller.finish(3L, null).getData();

        // 备案③：更新内容断言挪 captor（旧源逻辑真值）
        assertEquals(Inspection.ST_FINISHED, captor.getValue().getStatus());
        assertEquals("巡检无异常", captor.getValue().getResult());
        assertNotNull(captor.getValue().getFinishTime());
        assertEquals(Inspection.ST_FINISHED, result.getStatus());
        assertEquals("巡检无异常", result.getResult());
        assertNotNull(result.getFinishTime());
    }

    @Test
    void reportAbnormalRequiresDescription() {
        Inspection db = new Inspection();
        db.setId(3L);
        db.setDeleted(0); // 备案②
        when(inspectionMapper.selectById(3L)).thenReturn(db);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.reportAbnormal(3L, "  "));
        assertEquals("异常描述不能为空", ex.getMessage());
        verify(repairOrderService, never()).create(any(), any());
    }

    @Test
    void reportAbnormalCreatesLinkedWorkOrderAndFillsOrderNo() {
        Inspection db = new Inspection();
        db.setId(3L);
        db.setInspectType(2);
        db.setAddress("二号表井");
        db.setDeleted(0); // 备案②
        db.setStatus(Inspection.ST_PENDING); // 备案②（同族：ST_ABNORMAL==status 拆箱真值）
        Inspection done = new Inspection();
        done.setId(3L);
        done.setStatus(Inspection.ST_ABNORMAL);
        done.setAbnormalDesc("井盖破损");
        done.setOrderNo("WO-TEST-1");
        done.setFinishTime(LocalDateTime.now());
        when(inspectionMapper.selectById(3L)).thenReturn(db, done); // 备案③ 连续双桩
        when(inspectionMapper.updateById(any(Inspection.class))).thenReturn(1);
        RepairOrder created = new RepairOrder();
        created.setOrderNo("WO-TEST-1");
        when(repairOrderService.create(any(), any())).thenReturn(created);

        Inspection result = controller.reportAbnormal(3L, "井盖破损").getData();

        ArgumentCaptor<RepairOrder> captor = ArgumentCaptor.forClass(RepairOrder.class);
        verify(repairOrderService).create(captor.capture(), eq("admin"));
        RepairOrder order = captor.getValue();
        assertEquals(RepairOrder.TYPE_REPAIR, order.getOrderType());
        assertEquals(2, order.getPriority());
        assertTrue(order.getTitle().contains("巡检异常"));
        assertTrue(order.getTitle().contains("二号表井"));
        assertEquals("井盖破损", order.getDescription());
        assertEquals(Inspection.ST_ABNORMAL, result.getStatus());
        assertEquals("WO-TEST-1", result.getOrderNo());
        assertNotNull(result.getFinishTime());
    }

    @Test
    void mustGetMissingThrowsNotFound() {
        when(inspectionMapper.selectById(404L)).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class, () -> controller.finish(404L, "x"));
        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertEquals("巡检任务不存在：404", ex.getMessage());
    }

    @Test
    void trendClampsDaysIntoSevenToSixtyWindow() {
        // P4-B3（T7）trend 单测补齐（T2 遗留）：实码 Math.min(Math.max(days,7),60)——
        // 欠下界 3→7 行、超上界 100→60 行（WorkOrderControllerTest 同款）
        when(inspectionMapper.selectMaps(any())).thenReturn(List.of(), List.of());

        int underClamped = controller.trend(3).getData().size();
        int overClamped = controller.trend(100).getData().size();

        assertEquals(7, underClamped);
        assertEquals(60, overClamped);
        verify(inspectionMapper, times(2)).selectMaps(any());
    }

    @Test
    void trendPadsMissingDaysAndShapesDailyRow() {
        // days=7 窗口：聚合行仅含今日（末位 index 6），其余 6 日补零行；行键四件套定形
        // （date/created/finished/abnormal；abnormal 聚合透传，无 avg 类字段）
        String today = LocalDate.now().toString();
        when(inspectionMapper.selectMaps(any())).thenReturn(List.of(
                java.util.Map.of("d", today, "total", 5L, "finished", 2L, "abnormal", 1L)));

        List<java.util.Map<String, Object>> rows = controller.trend(7).getData();

        assertEquals(7, rows.size());
        // 补零行（窗口首日，无聚合数据）：created/finished/abnormal 三零
        java.util.Map<String, Object> first = rows.get(0);
        assertEquals(0L, first.get("created"));
        assertEquals(0L, first.get("finished"));
        assertEquals(0L, first.get("abnormal"));
        // 今日行（末位）：date=MM-dd 定形 + created/finished/abnormal 透传
        java.util.Map<String, Object> last = rows.get(6);
        assertEquals(LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("MM-dd")), last.get("date"));
        assertEquals(5L, last.get("created"));
        assertEquals(2L, last.get("finished"));
        assertEquals(1L, last.get("abnormal"));
    }

    /**
     * SecurityContext 测试桩（备案①内嵌实现——asset MeterInfoServiceImplTest setUp 同款装配）。
     */
    private static final class SecurityContextHolderSetup {

        private SecurityContextHolderSetup() {
        }

        static void login(long userId, String username) {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(userId, username, List.of()));
        }

        static void clear() {
            SecurityContextHolder.clearContext();
        }
    }
}
