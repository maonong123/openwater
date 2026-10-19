package org.openwater.billing.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 欠费催缴单 Excel 导出视图
 */
@Data
public class UrgeExcelVO {

    @ExcelProperty("户号")
    private String customerNo;

    @ExcelProperty("户名")
    private String customerName;

    @ExcelProperty("用水地址")
    private String address;

    @ExcelProperty("账单号")
    private String billNo;

    @ExcelProperty("出账日期")
    private String generateTime;

    @ExcelProperty("逾期天数")
    private String overdueDays;

    @ExcelProperty("用水量(吨)")
    private String usageAmount;

    @ExcelProperty("欠费本金(元)")
    private String unpaidAmount;

    @ExcelProperty("违约金(元)")
    private String lateFee;

    @ExcelProperty("应缴合计(元)")
    private String totalDue;

    @ExcelProperty("缴费截止日")
    private String payDeadline;
}
