package org.openwater.ops.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.ResultCode;
import org.openwater.ops.entity.Alarm;
import org.openwater.ops.service.AlarmService;
// 备案（自创决策①）：盘上 starter-security 无公共 SecurityContext 辅助类（plan ◆ 指令同款冲突）
// ——复制 InspectionControllerTest/NoticeControllerTest 内嵌 SecurityContextHolderSetup 同款
// 静态工具（principal=userId/credentials=username，JwtAuthenticationFilter 装配同款），
// 不新建公共类；login/clear 调用点逐字保留。
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 报警中心端点直测（T10 G1 补落盘自建——plan 无本测试块，参照盘上
 * InspectionControllerTest 1dc20cc 框架自写，全真实断言）。
 *
 * <p>备案（自创决策逐条备案）：
 * ① SecurityContext 辅助=文末内嵌 SecurityContextHolderSetup（见 import 处备案①）。
 * ② controller 纯透传形态（page/stats/timeliness/scan/handle 五端逻辑体逐字在
 * service，export 为 9 列循环）——直测以 stub 服务返回→透传断言+verify 参数收敛，
 * export 端 EasyExcel 直写 response 流无单测（WorkOrderController export 同族先例：
 * controller 无单测端归 T9 Gate 冒烟覆盖）。
 * ③ 测试数 5（指令 5~6 带宽下限收敛）：stats/timeliness 均单行透传合并为一法
 * statsAndTimelinessPassThrough（两透传断言齐备），module-ops 总数 35+5=40 落
 * 指令 39~40 带宽。
 * ④ handle 三参 verify：login(7L,"admin") 后 credentials=username，currentOperator
 * 三行款透传 eq("admin")；404 分支=impl BusinessException(NOT_FOUND「报警记录不存在：」)
 * 直透——doThrow/verify 同参收敛，controller 不吞不改。
 * ⑤ page 返回型断言 {@code Result<PageResult<Alarm>>}（差异③ PageResult.of 收敛）：
 * stub 服务返回 Page（total/records 手工 set）→断言 total/current/size/records 四件。
 * ⑥ scan/stats/timeliness 透传以 assertSame 断言（同引即透传最强形态）。
 */
class AlarmControllerTest {

    private AlarmController controller;
    private AlarmService alarmService;

    @BeforeEach
    void setUp() {
        alarmService = mock(AlarmService.class);
        controller = new AlarmController(alarmService);
        SecurityContextHolderSetup.login(7L, "admin");
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    void pageReturnsPagedResult() {
        Alarm row = new Alarm();
        row.setId(1L);
        row.setAlarmType(Alarm.TYPE_METER_ANOMALY);
        row.setStatus(0);
        Page<Alarm> page = new Page<>(1, 10);
        page.setTotal(1);
        page.setRecords(List.of(row));
        when(alarmService.page(1, 10, null, null, null)).thenReturn(page);

        PageResult<Alarm> data = controller.page(1, 10, null, null, null).getData(); // 备案⑤

        assertEquals(1, data.getTotal());
        assertEquals(1, data.getCurrent());
        assertEquals(10, data.getSize());
        assertEquals(1, data.getRecords().size());
        assertEquals(Alarm.TYPE_METER_ANOMALY, data.getRecords().get(0).getAlarmType());
        verify(alarmService).page(1, 10, null, null, null);
    }

    @Test
    void scanPassesThroughCounts() {
        Map<String, Object> created = new HashMap<>();
        created.put(Alarm.TYPE_METER_ANOMALY, 2L);
        created.put(Alarm.TYPE_BILL_OVERDUE, 1L);
        when(alarmService.scan()).thenReturn(created);

        Map<String, Object> data = controller.scan().getData(); // 备案⑥

        assertSame(created, data);
        verify(alarmService).scan();
    }

    @Test
    void handlePassesCurrentOperatorAsHandler() {
        Alarm handled = new Alarm();
        handled.setId(5L);
        handled.setStatus(1);
        handled.setHandler("admin");
        when(alarmService.handle(5L, "已转工单处理", "admin")).thenReturn(handled);

        Alarm data = controller.handle(5L, "已转工单处理").getData();

        assertEquals(1, data.getStatus());
        assertEquals("admin", data.getHandler());
        // 备案④：id/remark/operator 三参 eq 收敛——operator 来自 currentOperator() credentials
        verify(alarmService).handle(5L, "已转工单处理", "admin");
    }

    @Test
    void handleNotFoundPassesThrough() {
        // 备案④：impl 404 BusinessException 直透（controller 不吞不改）
        doThrow(new BusinessException(ResultCode.NOT_FOUND, "报警记录不存在：9"))
                .when(alarmService).handle(9L, null, "admin");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.handle(9L, null));

        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertEquals("报警记录不存在：9", ex.getMessage());
        verify(alarmService).handle(9L, null, "admin");
    }

    @Test
    void statsAndTimelinessPassThrough() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("total", 3L);
        Map<String, Object> timeliness = new HashMap<>();
        timeliness.put("avgHours", 1.5);

        when(alarmService.unhandledStats()).thenReturn(stats);
        when(alarmService.timeliness()).thenReturn(timeliness);

        assertSame(stats, controller.stats().getData()); // 备案⑥
        assertSame(timeliness, controller.timeliness().getData());
        verify(alarmService).unhandledStats();
        verify(alarmService).timeliness();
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
