package com.water.supply.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 操作日志 Excel 导出视图
 */
@Data
public class LogExcelVO {

    @ExcelProperty("模块")
    private String module;

    @ExcelProperty("操作")
    private String operation;

    @ExcelProperty("操作人")
    private String operatorName;

    @ExcelProperty("IP")
    private String ip;

    @ExcelProperty("状态")
    private String status;

    @ExcelProperty("耗时")
    private String costTime;

    @ExcelProperty("错误信息")
    private String errorMsg;

    @ExcelProperty("时间")
    private String createTime;
}
