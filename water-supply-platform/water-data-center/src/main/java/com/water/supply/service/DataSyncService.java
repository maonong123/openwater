package com.water.supply.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.water.supply.dto.CompanyDataDTO;
import com.water.supply.entity.DataSyncRecord;

/**
 * 数据接入记录服务
 */
public interface DataSyncService extends IService<DataSyncRecord> {

    /**
     * 保存一条接入记录（供 Kafka 消费者与手动上报接口复用）
     */
    DataSyncRecord saveSyncRecord(CompanyDataDTO dto);

    /**
     * 回写接入结果。只允许 PROCESSING(1)/FAILED(3) → SUCCESS(2)/FAILED(3)。
     */
    void markResult(Long id, int status, String failReason);

    /**
     * 按批次号查找（含逻辑删除过滤）。
     */
    DataSyncRecord findByBatchNo(String batchNo);
}
