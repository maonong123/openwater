package org.openwater.report.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 月度报表 Excel 导出视图（率列已由 pctText 前置格式化，全 String 列）。
 */
@Data
public class ReportExcelVO {

    @ExcelProperty("月份")
    private String month;

    @ExcelProperty("供水量(吨)")
    private String supply;

    @ExcelProperty("售水量(吨)")
    private String sold;

    @ExcelProperty("产销差率")
    private String nrw;

    @ExcelProperty("应收水费(元)")
    private String receivable;

    @ExcelProperty("实收水费(元)")
    private String received;

    @ExcelProperty("水费回收率")
    private String recovery;

    @ExcelProperty("供水量同比")
    private String supplyYoY;

    @ExcelProperty("售水量同比")
    private String soldYoY;
}
