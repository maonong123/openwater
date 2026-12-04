package org.openwater.payment.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.payment.entity.ReconcileRecord;
import org.openwater.payment.service.ReconcileService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 对账管理端点直测（对账执行为资金链关键操作：核销状态一致性）。
 *
 * <p>备案：
 * ① SecurityContext 辅助=文末内嵌 SecurityContextHolderSetup（AlarmControllerTest 同款）。
 * ② controller 纯透传形态（run 逻辑体逐字在 service）——直测以 stub 服务返回→透传断言+
 * verify 参数收敛；page 端含 lambdaQuery 无法纯 stub，归 Gate 冒烟覆盖。
 * ③ 对账执行为批量写操作，异常透传（BusinessException code/message 直透）为回归基线。
 */
class ReconcileControllerTest {

    private ReconcileController controller;
    private ReconcileService reconcileService;

    @BeforeEach
    void setUp() {
        reconcileService = mock(ReconcileService.class);
        controller = new ReconcileController(reconcileService);
        SecurityContextHolderSetup.login(7L, "admin");
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    void runPassesThroughAndReturnsRecords() {
        ReconcileRecord record = new ReconcileRecord();
        record.setBillNo("BILL-1");
        record.setStatus(ReconcileRecord.STATUS_CONSISTENT);
        List<ReconcileRecord> records = List.of(record);
        when(reconcileService.reconcileBatch(records)).thenReturn(records);

        List<ReconcileRecord> data = controller.run(records).getData();

        assertSame(records, data);
        assertEquals(1, data.size());
        assertEquals(ReconcileRecord.STATUS_CONSISTENT, data.get(0).getStatus());
        verify(reconcileService).reconcileBatch(records);
    }

    @Test
    void runPassesEmptyListThrough() {
        List<ReconcileRecord> empty = List.of();
        when(reconcileService.reconcileBatch(empty)).thenReturn(empty);

        List<ReconcileRecord> data = controller.run(empty).getData();

        assertEquals(0, data.size());
        verify(reconcileService).reconcileBatch(empty);
    }

    @Test
    void runBusinessExceptionPassesThrough() {
        List<ReconcileRecord> records = List.of(new ReconcileRecord());
        when(reconcileService.reconcileBatch(records))
                .thenThrow(new BusinessException(ResultCode.RECONCILE_FAILED, "对账执行失败"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.run(records));

        assertEquals(ResultCode.RECONCILE_FAILED.getCode(), ex.getCode());
        assertEquals("对账执行失败", ex.getMessage());
        verify(reconcileService).reconcileBatch(records);
    }

    /**
     * SecurityContext 测试桩（备案①）。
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
