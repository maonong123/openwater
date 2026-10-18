package org.openwater.metering.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 抄表 Excel 行 VO（port 自 water-service-meter/excel/MeterExcelVO 逐字；导出/导入共用列序）。
 */
@Data
public class MeterExcelVO {
    @ExcelProperty("用户编号")
    private String customerNo;
    @ExcelProperty("用户名")
    private String customerName;
    @ExcelProperty("公司编码")
    private String companyCode;
    @ExcelProperty("表号")
    private String meterNo;
    @ExcelProperty("上次读数")
    private BigDecimal lastRead;
    @ExcelProperty("本次读数")
    private BigDecimal currentRead;
    @ExcelProperty("本期用量")
    private BigDecimal usageAmount;
    @ExcelProperty("抄表时间")
    @DateTimeFormat("yyyy-MM-dd HH:mm:ss")
    private LocalDateTime readTime;
}
