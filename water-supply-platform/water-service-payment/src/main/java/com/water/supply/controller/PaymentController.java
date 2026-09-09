package com.water.supply.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.PaymentOrder;
import com.water.supply.result.Result;
import com.water.supply.security.InternalApi;
import com.water.supply.security.RequireRoles;
import com.water.supply.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

/**
 * 支付业务接口
 */
@RestController
@RequestMapping("/payment")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @InternalApi
    @SysLog(module = "支付管理", operation = "创建支付单")
    @Operation(summary = "创建支付单")
    @PostMapping("/create")
    public Result<PaymentOrder> create(@RequestBody PaymentOrder order) {
        return Result.success(paymentService.createPayment(order));
    }

    @RequireRoles({"admin", "paymanager"})
    @SysLog(module = "支付管理", operation = "支付成功回调")
    @Operation(summary = "支付成功回调")
    @PostMapping("/success")
    public Result<PaymentOrder> success(@RequestParam String paymentNo,
                                        @RequestParam String tradeNo) {
        return Result.success(paymentService.paySuccess(paymentNo, tradeNo));
    }

    @RequireRoles({"admin", "paymanager"})
    @SysLog(module = "支付管理", operation = "退款")
    @Operation(summary = "退款")
    @PostMapping("/refund")
    public Result<PaymentOrder> refund(@RequestParam String paymentNo,
                                       @RequestParam BigDecimal amount) {
        return Result.success(paymentService.refund(paymentNo, amount));
    }

    @SysLog(module = "支付管理", operation = "查询支付单")
    @Operation(summary = "分页查询支付单")
    @GetMapping("/page")
    public Result<Page<PaymentOrder>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                           @RequestParam(name = "size", defaultValue = "10") long size,
                                           @RequestParam(name = "payStatus", required = false) Integer payStatus) {
        return Result.success(paymentService.lambdaQuery()
                .eq(payStatus != null, PaymentOrder::getPayStatus, payStatus)
                .orderByDesc(PaymentOrder::getCreateTime)
                .page(new Page<>(current, size)));
    }
}
