package org.openwater.billing.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import com.alibaba.excel.annotation.format.NumberFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 账单 Excel 导出视图
 */
@Data
public class BillExcelVO {

    @ExcelProperty("账单号")
    private String billNo;

    @ExcelProperty("用户编号")
    private String customerNo;

    @ExcelProperty("用户名")
    private String customerName;

    @ExcelProperty("所属公司")
    private String companyCode;

    @ExcelProperty("账单月份")
    @DateTimeFormat("yyyy-MM")
    private LocalDate billMonth;

    @ExcelProperty("用水量(吨)")
    @NumberFormat("#.##")
    private BigDecimal usageAmount;

    @ExcelProperty("水费(元)")
    @NumberFormat("#.00")
    private BigDecimal waterFee;

    @ExcelProperty("污水处理费(元)")
    @NumberFormat("#.00")
    private BigDecimal sewageFee;

    @ExcelProperty("附加费(元)")
    @NumberFormat("#.00")
    private BigDecimal extraFee;

    @ExcelProperty("应收金额(元)")
    @NumberFormat("#.00")
    private BigDecimal totalAmount;

    @ExcelProperty("已收金额(元)")
    @NumberFormat("#.00")
    private BigDecimal paidAmount;

    @ExcelProperty("账单状态")
    private String statusText;

    @ExcelProperty("出账时间")
    @DateTimeFormat("yyyy-MM-dd HH:mm:ss")
    private LocalDateTime generateTime;
}
