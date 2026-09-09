package com.water.supply.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.water.supply.entity.MeterReadRecord;
import com.water.supply.excel.MeterExcelVO;

import java.util.List;

/**
 * 抄表服务
 */
public interface MeterReadService extends IService<MeterReadRecord> {

    /**
     * 提交一条抄表记录（自动计算本期用量）
     */
    MeterReadRecord submitMeterRead(MeterReadRecord record);

    /**
     * 列表查询用于 Excel 导出
     */
    List<MeterExcelVO> listForExport();

    /**
     * 从 Excel 数据导入
     */
    int importFromExcel(List<MeterExcelVO> list);
}
