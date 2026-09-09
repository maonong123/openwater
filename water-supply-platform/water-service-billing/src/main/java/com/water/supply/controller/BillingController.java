package com.water.supply.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.Bill;
import com.water.supply.excel.BillExcelVO;
import com.water.supply.result.Result;
import com.water.supply.security.InternalApi;
import com.water.supply.service.BillingService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 账单业务接口
 */
@RestController
@RequestMapping("/billing")
@RequiredArgsConstructor
public class BillingController {

    private final BillingService billingService;

    @SysLog(module = "账单管理", operation = "生成账单")
    @Operation(summary = "生成账单")
    @PostMapping("/generate")
    @InternalApi
    public Result<Bill> generate(@RequestBody Bill bill) {
        return Result.success(billingService.generateBill(bill));
    }

    @SysLog(module = "账单管理", operation = "批量生成账单")
    @Operation(summary = "批量生成账单")
    @PostMapping("/generate-batch")
    @InternalApi
    public Result<List<Bill>> generateBatch(@RequestBody List<Bill> bills) {
        return Result.success(billingService.generateBatch(bills));
    }

    @SysLog(module = "账单管理", operation = "账单核销")
    @Operation(summary = "核销/缴费")
    @PostMapping("/settle")
    @InternalApi
    public Result<Bill> settle(@RequestParam String billNo,
                               @RequestParam BigDecimal paidAmount) {
        return Result.success(billingService.settleBill(billNo, paidAmount));
    }

    @SysLog(module = "账单管理", operation = "账单回滚")
    @Operation(summary = "回滚账单（退款联动，按退款金额递减已缴）")
    @PostMapping("/rollback")
    @InternalApi
    public Result<Bill> rollback(@RequestParam String billNo,
                                 @RequestParam(required = false) BigDecimal refundAmount) {
        return Result.success(billingService.rollbackBill(billNo, refundAmount));
    }

    @SysLog(module = "账单管理", operation = "查询账单")
    @Operation(summary = "分页查询账单")
    @GetMapping("/page")
    public Result<Page<Bill>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                   @RequestParam(name = "size", defaultValue = "10") long size,
                                   @RequestParam(name = "status", required = false) Integer status) {
        return Result.success(billingService.lambdaQuery()
                .eq(status != null, Bill::getStatus, status)
                .orderByDesc(Bill::getGenerateTime)
                .page(new Page<>(current, size)));
    }

    @SysLog(module = "账单管理", operation = "导出账单")
    @Operation(summary = "导出账单为 Excel")
    @GetMapping("/export")
    public void export(HttpServletResponse response,
                       @RequestParam(name = "status", required = false) Integer status) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("bills", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<BillExcelVO> data = billingService.listForExport(status);
        EasyExcel.write(response.getOutputStream(), BillExcelVO.class).sheet("账单列表").doWrite(data);
    }
}
