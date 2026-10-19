package org.openwater.payment.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.service.PaymentService;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/**
 * 支付管理端点（4 端点=spec §5 矩阵 #1~#4；D-P3 旧 @InternalApi/@RequireRoles 收编为登录+权限码）。
 * success/refund 为资金链端点（R-P1/R-P2）。
 */
@RestController
@RequestMapping("/api/payment")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PreAuthorize("@ss.hasPermi('payment:pay:create')")
    @OperLog(module = "payment", action = "create-payment")
    @PostMapping("/create")
    public Result<PaymentOrder> create(@RequestBody PaymentOrder order) {
        return Result.success(paymentService.createPayment(order));
    }

    @PreAuthorize("@ss.hasPermi('payment:pay:success')")
    @OperLog(module = "payment", action = "pay-success")
    @PostMapping("/success")
    public Result<PaymentOrder> success(@RequestParam String paymentNo, @RequestParam String tradeNo) {
        return Result.success(paymentService.paySuccess(paymentNo, tradeNo));
    }

    @PreAuthorize("@ss.hasPermi('payment:pay:refund')")
    @OperLog(module = "payment", action = "refund")
    @PostMapping("/refund")
    public Result<PaymentOrder> refund(@RequestParam String paymentNo,
                                       @RequestParam(name = "amount", required = false) BigDecimal amount) {
        // amount 可选备案：service 层 null→全额退款语义对齐（旧源 impl L138）
        return Result.success(paymentService.refund(paymentNo, amount));
    }

    @PreAuthorize("@ss.hasPermi('payment:pay:query')")
    @GetMapping("/page")
    public Result<PageResult<PaymentOrder>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                                 @RequestParam(name = "size", defaultValue = "10") long size,
                                                 @RequestParam(name = "payStatus", required = false) Integer payStatus) {
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<PaymentOrder> p = paymentService.lambdaQuery()
                .eq(payStatus != null, PaymentOrder::getPayStatus, payStatus)
                .orderByDesc(PaymentOrder::getCreateTime)
                .page(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(current, size));
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }
}
