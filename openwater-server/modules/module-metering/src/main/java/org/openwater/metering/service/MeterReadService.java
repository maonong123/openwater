package org.openwater.metering.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.common.result.PageResult;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.excel.MeterExcelVO;

import java.util.List;

/**
 * 抄表服务（port 自 water-service-meter MeterReadService；page/anomalyCount/markNormal
 * 为旧 controller 层逻辑归位 Service 的 Step 1 同款增补）。
 */
public interface MeterReadService extends IService<MeterReadRecord> {

    /** 提交一条抄表记录（幂等重放；自动计算本期用量；异常检测三闸）。 */
    MeterReadRecord submitMeterRead(MeterReadRecord record);

    /** 分页查询（eq companyCode/status 非空才拼 + orderByDesc readTime）。 */
    PageResult<MeterReadRecord> page(long current, long size, String companyCode, Integer status);

    /** 异常记录标记为正常（待出账）；404/仅异常记录可标。 */
    boolean markNormal(Long id);

    /** 异常抄表记录数量（前端角标）。 */
    long anomalyCount();

    /** 列表查询用于 Excel 导出。 */
    List<MeterExcelVO> listForExport();

    /** 从 Excel 数据导入。 */
    int importFromExcel(List<MeterExcelVO> list);
}
