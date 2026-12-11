package com.water.supply.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.dto.CompanyDataDTO;
import com.water.supply.entity.DataSyncRecord;
import com.water.supply.enums.DataSyncStatusEnum;
import com.water.supply.exception.BusinessException;
import com.water.supply.mapper.DataSyncRecordMapper;
import com.water.supply.result.ResultCode;
import com.water.supply.service.DataSyncService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 数据接入记录服务实现
 */
@Slf4j
@Service
public class DataSyncServiceImpl extends ServiceImpl<DataSyncRecordMapper, DataSyncRecord>
        implements DataSyncService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DataSyncRecord saveSyncRecord(CompanyDataDTO dto) {
        if (dto == null) {
            throw new BusinessException(ResultCode.DATA_ACCESS_FAILED, "DTO 不能为空");
        }
        DataSyncRecord record = new DataSyncRecord();
        record.setBatchNo(dto.getBatchNo());
        record.setCompanyCode(dto.getCompanyCode());
        record.setCompanyLevel(dto.getCompanyLevel());
        record.setDataType(dto.getDataType());
        record.setDataCount(dto.getDataList() == null ? 0 : dto.getDataList().size());
        record.setStatus(DataSyncStatusEnum.PROCESSING.getCode());
        record.setFailReason(null);
        record.setSyncStartTime(parseTime(dto.getReportTime()));
        try {
            this.save(record);
        } catch (Exception e) {
            log.error("接入记录保存失败 batchNo={}", dto.getBatchNo(), e);
            throw new BusinessException(ResultCode.DATA_ACCESS_FAILED, "保存失败：" + e.getMessage());
        }
        log.info("接入记录已保存(处理中): batchNo={}, count={}", dto.getBatchNo(), record.getDataCount());
        return record;
    }

    @Override
    public void markResult(Long id, int status, String failReason) {
        if (id == null) {
            return;
        }
        DataSyncRecord db = this.getById(id);
        if (db == null) {
            return;
        }
        Integer cur = db.getStatus();
        if (cur != null && cur == DataSyncStatusEnum.SUCCESS.getCode()) {
            return;
        }
        if (status != DataSyncStatusEnum.SUCCESS.getCode()
                && status != DataSyncStatusEnum.FAILED.getCode()
                && status != DataSyncStatusEnum.DEAD_LETTER.getCode()) {
            throw new BusinessException(ResultCode.DATA_ACCESS_FAILED, "非法终态：" + status);
        }
        String reason = failReason;
        if (reason != null && reason.length() > 500) {
            reason = reason.substring(0, 500);
        }
        this.baseMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<DataSyncRecord>()
                .eq("id", id)
                .set("status", status)
                .set("fail_reason", reason)
                .set("sync_end_time", LocalDateTime.now()));
    }

    @Override
    public DataSyncRecord findByBatchNo(String batchNo) {
        if (!StringUtils.hasText(batchNo)) {
            return null;
        }
        return this.lambdaQuery().eq(DataSyncRecord::getBatchNo, batchNo).one();
    }

    private LocalDateTime parseTime(String time) {
        if (!StringUtils.hasText(time)) {
            return LocalDateTime.now();
        }
        try {
            return LocalDateTime.parse(time, FMT);
        } catch (Exception e) {
            return LocalDateTime.now();
        }
    }
}
