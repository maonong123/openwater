package org.openwater.metering.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.ResultCode;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.excel.MeterExcelVO;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.openwater.metering.service.MeterReadService;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 抄表服务实现（port 自 water-service-meter MeterReadServiceImpl 逐字；ResultCode/异常类换
 * org.openwater 同源对位：METER_READ_FAILED=1101 现成不新增枚举；spec §6.2）。
 */
@Slf4j
@Service
public class MeterReadServiceImpl extends ServiceImpl<MeterReadRecordMapper, MeterReadRecord>
        implements MeterReadService {

    public MeterReadServiceImpl(MeterReadRecordMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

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
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(history.size()), 2, RoundingMode.HALF_UP);
            if (usage.compareTo(avg.multiply(BigDecimal.valueOf(3))) > 0) {
                record.setStatus(MeterReadRecord.STATUS_ABNORMAL);
                log.warn("异常读数检测: customerNo={}, usage={}, 历史均值={}, 触发异常标记",
                        record.getCustomerNo(), usage, avg);
            }
        }
        if (record.getReadTime() == null) {
            record.setReadTime(LocalDateTime.now()); // 旧源死分支（幂等键校验已保证 readTime 非空），R-M2 备案逐字保留
        }
        if (record.getStatus() == null) {
            record.setStatus(MeterReadRecord.STATUS_PENDING);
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

    /** 自然键（幂等三元组）：customer_no+meter_no+read_time+deleted=0。 */
    private MeterReadRecord findByNaturalKey(MeterReadRecord record) {
        return baseMapper.selectOne(new QueryWrapper<MeterReadRecord>()
                .eq("customer_no", record.getCustomerNo()).eq("meter_no", record.getMeterNo())
                .eq("read_time", record.getReadTime()).eq("deleted", 0));
    }

    @Override
    public PageResult<MeterReadRecord> page(long current, long size, String companyCode, Integer status) {
        Page<MeterReadRecord> p = this.lambdaQuery()
                .eq(companyCode != null && !companyCode.isBlank(), MeterReadRecord::getCompanyCode, companyCode)
                .eq(status != null, MeterReadRecord::getStatus, status)
                .orderByDesc(MeterReadRecord::getReadTime)
                .page(new Page<>(current, size));
        return PageResult.of(p.getTotal(), p.getCurrent(), p.getSize(), p.getRecords());
    }

    @Override
    public boolean markNormal(Long id) {
        MeterReadRecord record = baseMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "抄表记录不存在");
        }
        if (record.getStatus() == null || record.getStatus() != MeterReadRecord.STATUS_ABNORMAL) {
            throw new BusinessException(ResultCode.METER_READ_FAILED, "仅异常记录可标记");
        }
        MeterReadRecord update = new MeterReadRecord();
        update.setId(id);
        update.setStatus(MeterReadRecord.STATUS_PENDING);
        this.updateById(update);
        return true;
    }

    @Override
    public long anomalyCount() {
        return this.lambdaQuery()
                .eq(MeterReadRecord::getStatus, MeterReadRecord.STATUS_ABNORMAL)
                .count();
    }

    /** 导出最大行数（防大库全量加载撑爆堆） */
    static final int EXPORT_MAX_ROWS = 50_000;

    @Override
    public List<MeterExcelVO> listForExport() {
        return this.page(new Page<>(1, EXPORT_MAX_ROWS)).getRecords().stream().map(r -> {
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
            if (r.getStatus() == null) r.setStatus(MeterReadRecord.STATUS_PENDING);
            if (r.getUsageAmount() == null && r.getCurrentRead() != null && r.getLastRead() != null) {
                r.setUsageAmount(r.getCurrentRead().subtract(r.getLastRead()));
            }
            return r;
        }).collect(Collectors.toList());
        this.saveBatch(records);
        return records.size();
    }
}
