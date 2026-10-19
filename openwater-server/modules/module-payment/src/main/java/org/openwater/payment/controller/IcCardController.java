package org.openwater.payment.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.entity.IcCardTrans;
import org.openwater.payment.excel.IcCardTransExcelVO;
import org.openwater.payment.mapper.IcCardTransMapper;
import org.openwater.payment.service.IcCardService;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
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
 * IC卡管理端点（7 端点=spec §5 矩阵 #5~#11；D-P3 收编权限码；D-P1 分布式锁在 service 层）。
 */
@RestController
@RequestMapping("/api/payment/iccard")
@RequiredArgsConstructor
public class IcCardController {

    private final IcCardService icCardService;
    private final IcCardTransMapper icCardTransMapper;

    @PreAuthorize("@ss.hasPermi('iccard:card:open')")
    @OperLog(module = "payment", action = "open-card")
    @PostMapping("/open")
    public Result<IcCard> open(@RequestBody IcCard card) {
        return Result.success(icCardService.openCard(card));
    }

    @PreAuthorize("@ss.hasPermi('iccard:card:recharge')")
    @OperLog(module = "payment", action = "recharge")
    @PostMapping("/recharge")
    public Result<IcCard> recharge(@RequestParam String cardNo, @RequestParam BigDecimal amount) {
        return Result.success(icCardService.recharge(cardNo, amount));
    }

    @PreAuthorize("@ss.hasPermi('iccard:card:consume')")
    @OperLog(module = "payment", action = "consume")
    @PostMapping("/consume")
    public Result<IcCard> consume(@RequestParam String cardNo, @RequestParam BigDecimal amount) {
        return Result.success(icCardService.consume(cardNo, amount));
    }

    @PreAuthorize("@ss.hasPermi('iccard:card:loss')")
    @OperLog(module = "payment", action = "report-loss")
    @PostMapping("/report-loss")
    public Result<IcCard> reportLoss(@RequestParam String cardNo) {
        return Result.success(icCardService.reportLoss(cardNo));
    }

    @PreAuthorize("@ss.hasPermi('iccard:card:query')")
    @GetMapping("/page")
    public Result<PageResult<IcCard>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                           @RequestParam(name = "size", defaultValue = "10") long size) {
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<IcCard> p = icCardService.lambdaQuery()
                .orderByDesc(IcCard::getCreateTime)
                .page(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(current, size));
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }

    @PreAuthorize("@ss.hasPermi('iccard:trans:query')")
    @GetMapping("/trans/page")
    public Result<PageResult<IcCardTrans>> transPage(@RequestParam(name = "current", defaultValue = "1") long current,
                                                     @RequestParam(name = "size", defaultValue = "10") long size,
                                                     @RequestParam(name = "cardNo", required = false) String cardNo) {
        LambdaQueryWrapper<IcCardTrans> wrapper = new LambdaQueryWrapper<IcCardTrans>()
                .eq(StringUtils.hasText(cardNo), IcCardTrans::getCardNo, cardNo)
                .orderByDesc(IcCardTrans::getCreateTime);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<IcCardTrans> p =
                icCardTransMapper.selectPage(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(current, size), wrapper);
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }

    @PreAuthorize("@ss.hasPermi('iccard:trans:export')")
    @OperLog(module = "payment", action = "export-iccard-trans")
    @GetMapping("/trans/export")
    public void exportTrans(HttpServletResponse response) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("iccard-trans", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<IcCardTransExcelVO> data = icCardService.listTransForExport();
        EasyExcel.write(response.getOutputStream(), IcCardTransExcelVO.class).sheet("IC卡流水").doWrite(data);
    }
}
