package org.openwater.ops.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 维修工单 Excel 导出视图
 */
@Data
public class WorkOrderExcelVO {

    @ExcelProperty("工单号")
    private String orderNo;

    @ExcelProperty("类型")
    private String orderType;

    @ExcelProperty("标题")
    private String title;

    @ExcelProperty("优先级")
    private String priority;

    @ExcelProperty("状态")
    private String status;

    @ExcelProperty("处理人")
    private String handler;

    @ExcelProperty("派单人")
    private String dispatcher;

    @ExcelProperty("处理结果")
    private String result;

    @ExcelProperty("创建时间")
    private String createTime;

    @ExcelProperty("完成时间")
    private String finishTime;
}
