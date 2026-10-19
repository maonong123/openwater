package org.openwater.payment.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import com.alibaba.excel.annotation.format.NumberFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * IC卡流水 Excel 导出视图（旧源 9 列逐字）
 */
@Data
public class IcCardTransExcelVO {

    @ExcelProperty("流水号")
    private String transNo;

    @ExcelProperty("卡号")
    private String cardNo;

    @ExcelProperty("用户编号")
    private String customerNo;

    @ExcelProperty("用户名称")
    private String customerName;

    @ExcelProperty("交易类型")
    private String transTypeText;

    @ExcelProperty("交易金额(元)")
    @NumberFormat("#.00")
    private BigDecimal amount;

    @ExcelProperty("交易前余额(元)")
    @NumberFormat("#.00")
    private BigDecimal balanceBefore;

    @ExcelProperty("交易后余额(元)")
    @NumberFormat("#.00")
    private BigDecimal balanceAfter;

    @ExcelProperty("交易时间")
    @DateTimeFormat("yyyy-MM-dd HH:mm:ss")
    private LocalDateTime transTime;

    @ExcelProperty("备注")
    private String remark;
}
