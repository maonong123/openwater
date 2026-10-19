package org.openwater.ops.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 报警 Excel 导出视图
 */
@Data
public class AlarmExcelVO {

    @ExcelProperty("级别")
    private String level;

    @ExcelProperty("类型")
    private String alarmType;

    @ExcelProperty("标题")
    private String title;

    @ExcelProperty("内容")
    private String content;

    @ExcelProperty("公司")
    private String companyCode;

    @ExcelProperty("状态")
    private String status;

    @ExcelProperty("处理人")
    private String handler;

    @ExcelProperty("处理备注")
    private String handleRemark;

    @ExcelProperty("报警时间")
    private String createTime;
}
