package org.openwater.billing.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.service.BillingService;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * 账单业务端点直测（资金链核销/回滚/生成的 controller 层透传与参数收敛）。
 *
 * <p>备案：
 * ① SecurityContext 辅助=文末内嵌 SecurityContextHolderSetup（AlarmControllerTest 同款）。
 * ② controller 纯透传形态（generate/generate-batch/settle/rollback 逻辑体逐字在 service）——
 * 直测以 stub 服务返回→透传断言+verify 参数收敛；page 端含 lambdaQuery 无法纯 stub，
 * export 端 EasyExcel 直写 response 流无单测（AlarmControllerTest 同族先例：归 Gate 冒烟覆盖）。
 * ③ settle/rollback 为资金关键端点，异常透传（BusinessException code/message 直透）为回归基线。
 */
class BillingControllerTest {

    private BillingController controller;
    private BillingService billingService;

    @BeforeEach
    void setUp() {
        billingService = mock(BillingService.class);
        controller = new BillingController(billingService);
        SecurityContextHolderSetup.login(7L, "admin");
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    void generatePassesThroughAndReturnsBill() {
        Bill bill = new Bill();
        bill.setBillNo("BILL-1");
        when(billingService.generateBill(bill)).thenReturn(bill);

        Bill data = controller.generate(bill).getData();

        assertSame(bill, data);
        verify(billingService).generateBill(bill);
    }

    @Test
    void generateBatchPassesThroughAndReturnsList() {
        Bill first = new Bill();
        first.setBillNo("BILL-1");
        Bill second = new Bill();
        second.setBillNo("BILL-2");
        List<Bill> batch = List.of(first, second);
        when(billingService.generateBatch(batch)).thenReturn(batch);

        List<Bill> data = controller.generateBatch(batch).getData();

        assertSame(batch, data);
        assertEquals(2, data.size());
        verify(billingService).generateBatch(batch);
    }

    @Test
    void settlePassesBillNoAndAmount() {
        Bill bill = new Bill();
        bill.setBillNo("BILL-1");
        when(billingService.settleBill("BILL-1", new BigDecimal("10.00"))).thenReturn(bill);

        Bill data = controller.settle("BILL-1", new BigDecimal("10.00")).getData();

        assertEquals("BILL-1", data.getBillNo());
        verify(billingService).settleBill("BILL-1", new BigDecimal("10.00"));
    }

    @Test
    void settleBusinessExceptionPassesThrough() {
        when(billingService.settleBill("BILL-404", new BigDecimal("10.00")))
                .thenThrow(new BusinessException(ResultCode.NOT_FOUND, "账单不存在：BILL-404"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.settle("BILL-404", new BigDecimal("10.00")));

        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertEquals("账单不存在：BILL-404", ex.getMessage());
        verify(billingService).settleBill("BILL-404", new BigDecimal("10.00"));
    }

    @Test
    void rollbackWithAmountPassesAmount() {
        Bill bill = new Bill();
        bill.setBillNo("BILL-1");
        when(billingService.rollbackBill("BILL-1", new BigDecimal("5.00"))).thenReturn(bill);

        Bill data = controller.rollback("BILL-1", new BigDecimal("5.00")).getData();

        assertEquals("BILL-1", data.getBillNo());
        verify(billingService).rollbackBill("BILL-1", new BigDecimal("5.00"));
    }

    @Test
    void rollbackWithoutAmountPassesNullForFullRefund() {
        Bill bill = new Bill();
        bill.setBillNo("BILL-1");
        when(billingService.rollbackBill(eq("BILL-1"), isNull())).thenReturn(bill);

        Bill data = controller.rollback("BILL-1", null).getData();

        assertEquals("BILL-1", data.getBillNo());
        // refundAmount 可选（required=false），null→全额退款语义由 service 层实现
        verify(billingService).rollbackBill(eq("BILL-1"), isNull());
    }

    @Test
    void rollbackBusinessExceptionPassesThrough() {
        when(billingService.rollbackBill("BILL-CANCELLED", new BigDecimal("5.00")))
                .thenThrow(new BusinessException(ResultCode.BILLING_FAILED, "账单已作废不可回滚"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.rollback("BILL-CANCELLED", new BigDecimal("5.00")));

        assertEquals(ResultCode.BILLING_FAILED.getCode(), ex.getCode());
        verify(billingService).rollbackBill("BILL-CANCELLED", new BigDecimal("5.00"));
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
