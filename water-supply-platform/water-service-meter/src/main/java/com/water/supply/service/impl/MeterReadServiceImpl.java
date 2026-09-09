package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.MeterReadRecord;
import com.water.supply.excel.MeterExcelVO;
import com.water.supply.exception.BusinessException;
import com.water.supply.mapper.MeterReadRecordMapper;
import com.water.supply.result.ResultCode;
import com.water.supply.service.MeterReadService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 抄表服务实现
 */
@Slf4j
@Service
public class MeterReadServiceImpl extends ServiceImpl<MeterReadRecordMapper, MeterReadRecord>
        implements MeterReadService {

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MeterReadRecord submitMeterRead(MeterReadRecord record) {
        if (record == null || record.getCustomerNo() == null || record.getCustomerNo().isBlank()
                || record.getMeterNo() == null || record.getMeterNo().isBlank() || record.getReadTime() == null) {
            throw new BusinessException(ResultCode.METER_READ_FAILED, "抄表幂等键缺失：用户编号/表号/抄表时间不能为空");
        }
        MeterReadRecord existing = findByNaturalKey(record);
        if (existing != null) return existing;
        if (record.getCurrentRead() == null || record.getLastRead() == null) {
            throw new BusinessException(ResultCode.METER_READ_FAILED, "读数不能为空");
        }
        if (record.getCurrentRead().compareTo(record.getLastRead()) < 0) {
            throw new BusinessException(ResultCode.METER_READ_FAILED, "本次读数不能小于上次读数");
        }
        BigDecimal usage = record.getCurrentRead().subtract(record.getLastRead());
        record.setUsageAmount(usage);
        // 异常检测：当该用户有 >=3 条历史记录且本期用量超过历史均值 3 倍（且大于 10 吨）时标记为异常(2)
        long histCount = this.lambdaQuery()
                .eq(MeterReadRecord::getCustomerNo, record.getCustomerNo())
                .ne(MeterReadRecord::getId, record.getId() == null ? -1L : record.getId())
                .count();
        if (histCount >= 3 && usage.compareTo(BigDecimal.TEN) > 0) {
            List<MeterReadRecord> history = this.lambdaQuery()
                    .eq(MeterReadRecord::getCustomerNo, record.getCustomerNo())
                    .ne(MeterReadRecord::getId, record.getId() == null ? -1L : record.getId())
                    .orderByDesc(MeterReadRecord::getReadTime)
                    .last("LIMIT 20")
                    .list();
            BigDecimal avg = history.stream()
                    .map(MeterReadRecord::getUsageAmount)
                    .filter(java.util.Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(history.size()), 2, java.math.RoundingMode.HALF_UP);
            if (usage.compareTo(avg.multiply(BigDecimal.valueOf(3))) > 0) {
                record.setStatus(2); // 异常
                log.warn("异常读数检测: customerNo={}, usage={}, 历史均值={}, 触发异常标记",
                        record.getCustomerNo(), usage, avg);
            }
        }
        if (record.getReadTime() == null) {
            record.setReadTime(LocalDateTime.now());
        }
        if (record.getStatus() == null) {
            record.setStatus(0);
        }
        try {
            this.save(record);
            return record;
        } catch (DataIntegrityViolationException ex) {
            existing = findByNaturalKey(record);
            if (existing != null) return existing;
            throw new BusinessException(ResultCode.METER_READ_FAILED, "抄表保存失败");
        }
    }

    private MeterReadRecord findByNaturalKey(MeterReadRecord record) {
        return baseMapper.selectOne(new QueryWrapper<MeterReadRecord>()
                .eq("customer_no", record.getCustomerNo()).eq("meter_no", record.getMeterNo())
                .eq("read_time", record.getReadTime()).eq("deleted", 0));
    }

    @Override
    public List<MeterExcelVO> listForExport() {
        List<MeterReadRecord> list = this.list();
        return list.stream().map(r -> {
            MeterExcelVO vo = new MeterExcelVO();
            BeanUtils.copyProperties(r, vo);
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int importFromExcel(List<MeterExcelVO> list) {
        if (list == null || list.isEmpty()) return 0;
        List<MeterReadRecord> records = list.stream().map(vo -> {
            MeterReadRecord r = new MeterReadRecord();
            BeanUtils.copyProperties(vo, r);
            if (r.getStatus() == null) r.setStatus(0);
            if (r.getUsageAmount() == null && r.getCurrentRead() != null && r.getLastRead() != null) {
                r.setUsageAmount(r.getCurrentRead().subtract(r.getLastRead()));
            }
            return r;
        }).collect(Collectors.toList());
        this.saveBatch(records);
        return records.size();
    }
}
