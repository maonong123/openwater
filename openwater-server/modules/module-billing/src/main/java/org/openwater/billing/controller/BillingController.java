package org.openwater.billing.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.excel.BillExcelVO;
import org.openwater.billing.service.BillingService;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 账单业务接口（spec §5 端点矩阵 #1~#6：D-B2 旧 @InternalApi 收编为登录+权限码；
 * 核销/回滚为资金链端点 R-B2/R-B3，Step 4 payment 服务层直调 BillingService 不走 HTTP）。
 *
 * <p>鉴权：方法级 {@code @PreAuthorize("@ss.hasPermi(...)")}（bean "ss"；operator 未授
 * billing:* → 403 负检查样本）。权限码唯一事实源=V9__billing_seed.sql BUTTON 行。
 */
@RestController
@RequestMapping("/api/billing")
@RequiredArgsConstructor
public class BillingController {

    private final BillingService billingService;

    @PreAuthorize("@ss.hasPermi('billing:bill:generate')")
    @OperLog(module = "billing", action = "generate-bill")
    @PostMapping("/generate")
    public Result<Bill> generate(@RequestBody Bill bill) {
        return Result.success(billingService.generateBill(bill));
    }

    @PreAuthorize("@ss.hasPermi('billing:bill:generate-batch')")
    @OperLog(module = "billing", action = "generate-batch")
    @PostMapping("/generate-batch")
    public Result<List<Bill>> generateBatch(@RequestBody List<Bill> bills) {
        return Result.success(billingService.generateBatch(bills));
    }

    @PreAuthorize("@ss.hasPermi('billing:bill:settle')")
    @OperLog(module = "billing", action = "settle-bill")
    @PostMapping("/settle")
    public Result<Bill> settle(@RequestParam String billNo,
                               @RequestParam BigDecimal paidAmount) {
        return Result.success(billingService.settleBill(billNo, paidAmount));
    }

    @PreAuthorize("@ss.hasPermi('billing:bill:rollback')")
    @OperLog(module = "billing", action = "rollback-bill")
    @PostMapping("/rollback")
    public Result<Bill> rollback(@RequestParam String billNo,
                                 @RequestParam(required = false) BigDecimal refundAmount) {
        return Result.success(billingService.rollbackBill(billNo, refundAmount));
    }

    @PreAuthorize("@ss.hasPermi('billing:bill:query')")
    @GetMapping("/page")
    public Result<PageResult<Bill>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                         @RequestParam(name = "size", defaultValue = "10") long size,
                                         @RequestParam(name = "status", required = false) Integer status) {
        Page<Bill> p = billingService.lambdaQuery()
                .eq(status != null, Bill::getStatus, status)
                .orderByDesc(Bill::getGenerateTime)
                .page(new Page<>(current, size));
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }

    @PreAuthorize("@ss.hasPermi('billing:bill:export')")
    @OperLog(module = "billing", action = "export-bill")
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
