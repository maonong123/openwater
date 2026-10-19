package org.openwater.ops.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 巡检任务 Excel 导出视图
 */
@Data
public class InspectionExcelVO {

    @ExcelProperty("巡检单号")
    private String inspectNo;

    @ExcelProperty("类型")
    private String inspectType;

    @ExcelProperty("巡检区域/位置")
    private String address;

    @ExcelProperty("公司")
    private String companyCode;

    @ExcelProperty("巡检人")
    private String inspector;

    @ExcelProperty("计划日期")
    private String planDate;

    @ExcelProperty("状态")
    private String status;

    @ExcelProperty("巡检结果")
    private String result;

    @ExcelProperty("异常描述")
    private String abnormalDesc;

    @ExcelProperty("联动工单号")
    private String orderNo;

    @ExcelProperty("完成时间")
    private String finishTime;
}
