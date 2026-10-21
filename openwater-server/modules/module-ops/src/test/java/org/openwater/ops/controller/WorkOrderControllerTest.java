package org.openwater.ops.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
// 备案（先例 ReportControllerTest import 处同款）：IService.listMaps Wrapper/IPage 双重载
// 裸 any() 编译二义——桩/verify 用显式类型见证 ArgumentMatchers.<Wrapper<RepairOrder>>any()
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.mockito.ArgumentMatchers;
import org.openwater.ops.entity.RepairOrder;
import org.openwater.ops.service.RepairOrderService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 维修工单 trend 端点直测（controller 内联逻辑保真形态，先例 InspectionControllerTest/
 * DashboardControllerTest 同款直构）。
 *
 * <p>Phase ③ B1-3 债务收口（spec §2 表「单测缺口四件」之一：workorder trend）。
 * 甄别备案：
 * ① trend 实码定位——RepairOrderServiceImpl 无 trend()（仅 timeliness() 聚合），trend 内联
 * 逻辑在本控制器 {@link WorkOrderController#timelinessTrend}（days clamp 7..60+逐日补零行，
 * 行键 date/created/finished/avgFinishHours）；T5 备案「trend 内联逻辑归 T9 Gate 冒烟覆盖」
 * 被 B1-3 spec（7fc3def，晚于 T5）定稿取代——unit 补测于本类。
 * ② ae22c17 已补 RepairOrderServiceImpl.timeliness()（/timeliness 聚合端，此前确无覆盖）——
 * 相邻项非本项，trend 单测缺口仍开，本类补齐（plan Task 2 Step 1①「无 trend 测则补」）。
 * ③ DOI 第二路径（MeterReadServiceImplTest C9 撞 uk→回查命中返 existing/回查空→保存失败
 * 双分支）与 refund 抢占失败、Dashboard cached 读写降级均已闭（ae22c17+存量），零改动。
 * ④ 禁 MySQL/Redis/HTTP：service 全 mock（IService.listMaps Mockito 拦截 default 方法），
 * 纯内存断言。
 */
class WorkOrderControllerTest {

    private WorkOrderController controller;
    private RepairOrderService repairOrderService;

    @BeforeEach
    void setUp() {
        repairOrderService = mock(RepairOrderService.class);
        controller = new WorkOrderController(repairOrderService);
    }

    @Test
    void trendClampsDaysIntoSevenToSixtyWindow() {
        // 实码 L144 Math.min(Math.max(days,7),60)：欠下界 3→7 行、超上界 100→60 行；
        // 每次调用双聚合查询（created+finished），两调用共 4 次 listMaps
        when(repairOrderService.listMaps(ArgumentMatchers.<Wrapper<RepairOrder>>any())).thenReturn(
                List.of(), List.of(), List.of(), List.of());

        int underClamped = controller.timelinessTrend(3).getData().size();
        int overClamped = controller.timelinessTrend(100).getData().size();

        assertEquals(7, underClamped);
        assertEquals(60, overClamped);
        verify(repairOrderService, times(4)).listMaps(ArgumentMatchers.<Wrapper<RepairOrder>>any());
    }

    @Test
    void trendPadsMissingDaysAndShapesDailyRow() {
        // days=7 窗口：聚合行仅含今日（末位 index 6），其余 6 日补零行；行键四件套定形
        // avg_h 口径=SQL 已折小时（MINUTE/60.0），Java 侧仅 asDecimal→doubleValue→setScale(1,HALF_UP)
        String today = LocalDate.now().toString();
        when(repairOrderService.listMaps(ArgumentMatchers.<Wrapper<RepairOrder>>any())).thenReturn(
                List.of(Map.of("d", today, "created", 5L)),
                List.of(Map.of("d", today, "finished", 2L, "avg_h", new BigDecimal("1.55"))));

        List<Map<String, Object>> rows = controller.timelinessTrend(7).getData();

        assertEquals(7, rows.size());
        // 补零行（窗口首日，无聚合数据）：created/finished 双零 + avgFinishHours 零值
        Map<String, Object> first = rows.get(0);
        assertEquals(0L, first.get("created"));
        assertEquals(0L, first.get("finished"));
        assertEquals(0, new BigDecimal("0.0").compareTo((BigDecimal) first.get("avgFinishHours")));
        // 今日行（末位）：date=MM-dd 定形 + created/finished 透传 + avgFinishHours HALF_UP 进位
        Map<String, Object> last = rows.get(6);
        assertEquals(LocalDate.now().format(DateTimeFormatter.ofPattern("MM-dd")), last.get("date"));
        assertEquals(5L, last.get("created"));
        assertEquals(2L, last.get("finished"));
        assertEquals(0, new BigDecimal("1.6").compareTo((BigDecimal) last.get("avgFinishHours")));
    }
}
