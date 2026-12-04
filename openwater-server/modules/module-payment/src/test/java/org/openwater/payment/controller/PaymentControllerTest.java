package org.openwater.payment.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.ResultCode;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.service.PaymentService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * 支付管理端点直测（资金链路 R-P1/R-P2 的 controller 层透传与参数收敛）。
 *
 * <p>备案：
 * ① SecurityContext 辅助=文末内嵌 SecurityContextHolderSetup（AlarmControllerTest 同款），
 * 支付资金链端点走 @PreAuthorize，直测时按登录态装配。
 * ② controller 纯透传形态（create/success/refund 逻辑体逐字在 service）——
 * 直测以 stub 服务返回→透传断言+verify 参数收敛；page 端含 lambdaQuery 无法纯 stub，
 * 本测试仅覆盖 create/success/refund 三资金链端点，page 归冒烟覆盖。
 * ③ success/refund 为资金关键端点，异常透传（BusinessException code/message 直透）为回归基线。
 */
class PaymentControllerTest {

    private PaymentController controller;
    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        paymentService = mock(PaymentService.class);
        controller = new PaymentController(paymentService);
        SecurityContextHolderSetup.login(7L, "admin");
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    void createPassesThroughAndReturnsOrder() {
        PaymentOrder order = new OrderBuilder().paymentNo("PAY-1").payAmount(BigDecimal.TEN).status(PaymentOrder.STATUS_CREATED).build();
        when(paymentService.createPayment(order)).thenReturn(order);

        PaymentOrder data = controller.create(order).getData();

        assertSame(order, data);
        verify(paymentService).createPayment(order);
    }

    @Test
    void successPassesPaymentNoAndTradeNo() {
        PaymentOrder order = new OrderBuilder().paymentNo("PAY-1").status(PaymentOrder.STATUS_SUCCESS).build();
        when(paymentService.paySuccess("PAY-1", "TR-1")).thenReturn(order);

        PaymentOrder data = controller.success("PAY-1", "TR-1").getData();

        assertEquals(PaymentOrder.STATUS_SUCCESS, data.getPayStatus());
        verify(paymentService).paySuccess("PAY-1", "TR-1");
    }

    @Test
    void successBusinessExceptionPassesThrough() {
        when(paymentService.paySuccess("PAY-404", "TR-404"))
                .thenThrow(new BusinessException(ResultCode.PAYMENT_FAILED, "支付单不存在：PAY-404"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.success("PAY-404", "TR-404"));

        assertEquals(ResultCode.PAYMENT_FAILED.getCode(), ex.getCode());
        assertEquals("支付单不存在：PAY-404", ex.getMessage());
        verify(paymentService).paySuccess("PAY-404", "TR-404");
    }

    @Test
    void refundWithExplicitAmountPassesAmount() {
        PaymentOrder order = new OrderBuilder().paymentNo("PAY-1").status(PaymentOrder.STATUS_REFUNDED).build();
        when(paymentService.refund("PAY-1", new BigDecimal("5.00"))).thenReturn(order);

        PaymentOrder data = controller.refund("PAY-1", new BigDecimal("5.00")).getData();

        assertEquals(PaymentOrder.STATUS_REFUNDED, data.getPayStatus());
        verify(paymentService).refund("PAY-1", new BigDecimal("5.00"));
    }

    @Test
    void refundWithoutAmountPassesNullForFullRefund() {
        PaymentOrder order = new OrderBuilder().paymentNo("PAY-1").status(PaymentOrder.STATUS_REFUNDED).build();
        when(paymentService.refund(eq("PAY-1"), isNull())).thenReturn(order);

        PaymentOrder data = controller.refund("PAY-1", null).getData();

        assertEquals(PaymentOrder.STATUS_REFUNDED, data.getPayStatus());
        // 备案③：amount 可选（required=false），null→全额退款语义由 service 层实现
        verify(paymentService).refund(eq("PAY-1"), isNull());
    }

    @Test
    void refundBusinessExceptionPassesThrough() {
        when(paymentService.refund("PAY-REFUNDED", null))
                .thenThrow(new BusinessException(ResultCode.PAYMENT_FAILED, "已退款单不可重复退款"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.refund("PAY-REFUNDED", null));

        assertEquals(ResultCode.PAYMENT_FAILED.getCode(), ex.getCode());
        verify(paymentService).refund("PAY-REFUNDED", null);
    }

    /**
     * 测试数据构造（减少 new+set 样板）。
     */
    private static final class OrderBuilder {
        private final PaymentOrder order = new PaymentOrder();

        OrderBuilder paymentNo(String paymentNo) {
            order.setPaymentNo(paymentNo);
            return this;
        }

        OrderBuilder payAmount(BigDecimal payAmount) {
            order.setPayAmount(payAmount);
            return this;
        }

        OrderBuilder status(int status) {
            order.setPayStatus(status);
            return this;
        }

        PaymentOrder build() {
            return order;
        }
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
