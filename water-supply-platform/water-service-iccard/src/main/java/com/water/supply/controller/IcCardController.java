package com.water.supply.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.IcCard;
import com.water.supply.entity.IcCardTrans;
import com.water.supply.excel.IcCardTransExcelVO;
import com.water.supply.mapper.IcCardTransMapper;
import com.water.supply.result.Result;
import com.water.supply.security.InternalApi;
import com.water.supply.security.RequireRoles;
import com.water.supply.service.IcCardService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * IC卡业务接口
 */
@RestController
@RequestMapping("/iccard")
@RequiredArgsConstructor
public class IcCardController {

    private final IcCardService icCardService;
    private final IcCardTransMapper icCardTransMapper;

    @InternalApi
    @SysLog(module = "IC卡管理", operation = "开卡")
    @Operation(summary = "开卡")
    @PostMapping("/open")
    public Result<IcCard> open(@RequestBody IcCard card) {
        return Result.success(icCardService.openCard(card));
    }

    @RequireRoles({"admin", "manager", "operator"})
    @SysLog(module = "IC卡管理", operation = "充值")
    @Operation(summary = "充值")
    @PostMapping("/recharge")
    public Result<IcCard> recharge(@RequestParam String cardNo,
                                   @RequestParam BigDecimal amount) {
        return Result.success(icCardService.recharge(cardNo, amount));
    }

    @RequireRoles({"admin", "manager", "operator"})
    @SysLog(module = "IC卡管理", operation = "扣费")
    @Operation(summary = "消费/写卡扣费")
    @PostMapping("/consume")
    public Result<IcCard> consume(@RequestParam String cardNo,
                                  @RequestParam BigDecimal amount) {
        return Result.success(icCardService.consume(cardNo, amount));
    }

    @RequireRoles({"admin", "manager", "operator"})
    @SysLog(module = "IC卡管理", operation = "挂失")
    @Operation(summary = "挂失")
    @PostMapping("/report-loss")
    public Result<IcCard> reportLoss(@RequestParam String cardNo) {
        return Result.success(icCardService.reportLoss(cardNo));
    }

    @SysLog(module = "IC卡管理", operation = "查询IC卡")
    @Operation(summary = "分页查询IC卡")
    @GetMapping("/page")
    public Result<Page<IcCard>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                     @RequestParam(name = "size", defaultValue = "10") long size) {
        return Result.success(icCardService.lambdaQuery()
                .orderByDesc(IcCard::getCreateTime)
                .page(new Page<>(current, size)));
    }

    @SysLog(module = "IC卡管理", operation = "查询流水")
    @Operation(summary = "分页查询卡资金流水")
    @GetMapping("/trans/page")
    public Result<Page<IcCardTrans>> transPage(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "cardNo", required = false) String cardNo) {
        LambdaQueryWrapper<IcCardTrans> w = new LambdaQueryWrapper<>();
        if (cardNo != null && !cardNo.isBlank()) w.eq(IcCardTrans::getCardNo, cardNo);
        w.orderByDesc(IcCardTrans::getCreateTime);
        return Result.success(icCardTransMapper.selectPage(new Page<>(current, size), w));
    }

    @SysLog(module = "IC卡管理", operation = "导出流水")
    @Operation(summary = "导出IC卡资金流水为 Excel")
    @GetMapping("/trans/export")
    public void transExport(HttpServletResponse response) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("iccard-trans", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<IcCardTransExcelVO> data = icCardService.listTransForExport();
        EasyExcel.write(response.getOutputStream(), IcCardTransExcelVO.class)
                .sheet("IC卡流水")
                .doWrite(data);
    }
}
