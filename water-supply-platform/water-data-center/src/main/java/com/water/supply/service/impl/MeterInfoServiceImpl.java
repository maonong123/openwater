package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.MeterChange;
import com.water.supply.entity.MeterInfo;
import com.water.supply.exception.BusinessException;
import com.water.supply.mapper.MeterChangeMapper;
import com.water.supply.mapper.MeterInfoMapper;
import com.water.supply.result.ResultCode;
import com.water.supply.service.MeterInfoService;
import com.water.supply.util.Aggregates;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 表务管理服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MeterInfoServiceImpl extends ServiceImpl<MeterInfoMapper, MeterInfo> implements MeterInfoService {

    private final MeterChangeMapper meterChangeMapper;

    @Override
    public Page<MeterInfo> page(long current, long size, String keyword, String companyCode, Integer status) {
        LambdaQueryWrapper<MeterInfo> w = new LambdaQueryWrapper<>();
        w.eq(MeterInfo::getDeleted, 0)
                .and(StringUtils.hasText(keyword), wr -> wr
                        .like(MeterInfo::getMeterNo, keyword)
                        .or().like(MeterInfo::getCustomerNo, keyword)
                        .or().like(MeterInfo::getInstallAddress, keyword))
                .eq(StringUtils.hasText(companyCode), MeterInfo::getCompanyCode, companyCode)
                .eq(status != null, MeterInfo::getStatus, status)
                .orderByDesc(MeterInfo::getCreateTime);
        return this.page(new Page<>(current, size), w);
    }

    @Override
    public MeterInfo saveMeter(MeterInfo meter) {
        checkNoUnique(meter.getMeterNo(), null);
        meter.setId(null);
        meter.setDeleted(0);
        if (meter.getStatus() == null) meter.setStatus(MeterInfo.ST_IN_USE);
        this.save(meter);
        log.info("新增水表档案: {}", meter.getMeterNo());
        return meter;
    }

    @Override
    public MeterInfo updateMeter(MeterInfo meter) {
        if (meter.getId() == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "水表ID不能为空");
        }
        if (this.getById(meter.getId()) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "水表不存在：" + meter.getId());
        }
        checkNoUnique(meter.getMeterNo(), meter.getId());
        this.updateById(meter);
        return this.getById(meter.getId());
    }

    private void checkNoUnique(String meterNo, Long excludeId) {
        if (!StringUtils.hasText(meterNo)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "表号不能为空");
        }
        Long count = this.lambdaQuery()
                .eq(MeterInfo::getMeterNo, meterNo)
                .ne(excludeId != null, MeterInfo::getId, excludeId)
                .count();
        if (count > 0) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "表号已存在：" + meterNo);
        }
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        if (status == null || status < 0 || status > 4) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "状态值非法");
        }
        this.update(new LambdaUpdateWrapper<MeterInfo>()
                .eq(MeterInfo::getId, id)
                .set(MeterInfo::getStatus, status));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> changeMeter(MeterChange change, String operator) {
        if (change.getChangeType() == null || change.getChangeType() < 1 || change.getChangeType() > 3) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "流转类型非法");
        }
        MeterInfo old = null;
        if (StringUtils.hasText(change.getOldMeterNo())) {
            old = this.lambdaQuery().eq(MeterInfo::getMeterNo, change.getOldMeterNo()).one();
            if (old == null) {
                throw new BusinessException(ResultCode.NOT_FOUND, "原表不存在：" + change.getOldMeterNo());
            }
        } else {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "原表号不能为空");
        }

        MeterInfo created = null;
        if (change.getChangeType() == MeterChange.TYPE_REPLACE) {
            // 换表：新表建档在用，旧表拆除
            if (!StringUtils.hasText(change.getNewMeterNo())) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED, "换表必须填写新表号");
            }
            MeterInfo proto = new MeterInfo();
            proto.setMeterNo(change.getNewMeterNo());
            proto.setMeterModel(old.getMeterModel());
            proto.setManufacturer(old.getManufacturer());
            proto.setCaliber(old.getCaliber());
            proto.setInstallDate(java.time.LocalDate.now());
            proto.setInstallAddress(old.getInstallAddress());
            proto.setCustomerNo(StringUtils.hasText(change.getCustomerNo())
                    ? change.getCustomerNo() : old.getCustomerNo());
            proto.setCompanyCode(StringUtils.hasText(change.getCompanyCode())
                    ? change.getCompanyCode() : old.getCompanyCode());
            created = saveMeter(proto);
            this.update(new LambdaUpdateWrapper<MeterInfo>()
                    .eq(MeterInfo::getId, old.getId())
                    .set(MeterInfo::getStatus, MeterInfo.ST_REMOVED));
        } else if (change.getChangeType() == MeterChange.TYPE_REPAIR) {
            // 维修完成：恢复在用
            this.update(new LambdaUpdateWrapper<MeterInfo>()
                    .eq(MeterInfo::getId, old.getId())
                    .set(MeterInfo::getStatus, MeterInfo.ST_IN_USE));
        } else {
            // 拆表：报废
            this.update(new LambdaUpdateWrapper<MeterInfo>()
                    .eq(MeterInfo::getId, old.getId())
                    .set(MeterInfo::getStatus, MeterInfo.ST_SCRAPPED));
        }

        change.setOperator(StringUtils.hasText(operator) ? operator : "系统");
        change.setDeleted(0);
        if (!StringUtils.hasText(change.getCustomerNo())) change.setCustomerNo(old.getCustomerNo());
        if (!StringUtils.hasText(change.getCompanyCode())) change.setCompanyCode(old.getCompanyCode());
        meterChangeMapper.insert(change);
        log.info("表务流转完成: type={}, old={}, new={}, operator={}",
                change.getChangeType(), change.getOldMeterNo(), change.getNewMeterNo(), change.getOperator());

        Map<String, Object> result = new HashMap<>();
        result.put("old", old.getMeterNo());
        result.put("new", created == null ? null : created.getMeterNo());
        result.put("changeId", change.getId());
        return result;
    }

    @Override
    public List<MeterChange> changes(String customerNo, String meterNo) {
        LambdaQueryWrapper<MeterChange> w = new LambdaQueryWrapper<>();
        w.eq(MeterChange::getDeleted, 0)
                .and(StringUtils.hasText(customerNo) || StringUtils.hasText(meterNo), wr -> {
                    if (StringUtils.hasText(customerNo)) wr.eq(MeterChange::getCustomerNo, customerNo);
                    if (StringUtils.hasText(meterNo)) {
                        wr.or(wr2 -> wr2.eq(MeterChange::getOldMeterNo, meterNo)
                                .or().eq(MeterChange::getNewMeterNo, meterNo));
                    }
                })
                .orderByDesc(MeterChange::getCreateTime)
                .last("LIMIT 20");
        return meterChangeMapper.selectList(w);
    }

    @Override
    public Map<String, Object> stats() {
        // 按状态分组计数（SQL 聚合；status 为 null 归入 -1 组，与原实现口径一致）
        Map<Integer, Long> byStatus = new HashMap<>();
        long total = 0;
        for (Map<String, Object> r : this.listMaps(new QueryWrapper<MeterInfo>()
                .select("COALESCE(status, -1) AS st", "COUNT(*) AS c")
                .eq("deleted", 0)
                .groupBy("st"))) {
            long c = Aggregates.asLong(r.get("c"));
            byStatus.put((int) Aggregates.asLong(r.get("st")), c);
            total += c;
        }
        long inUse = byStatus.getOrDefault(MeterInfo.ST_IN_USE, 0L);
        long fault = byStatus.getOrDefault(MeterInfo.ST_FAULT, 0L);
        // 故障率 = 故障 / (在用 + 故障)
        BigDecimal faultRate = (inUse + fault) == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(fault).divide(BigDecimal.valueOf(inUse + fault), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
        Map<String, Object> stats = new HashMap<>();
        stats.put("total", total);
        stats.put("inUse", inUse);
        stats.put("suspended", byStatus.getOrDefault(MeterInfo.ST_SUSPENDED, 0L));
        stats.put("fault", fault);
        stats.put("removed", byStatus.getOrDefault(MeterInfo.ST_REMOVED, 0L));
        stats.put("scrapped", byStatus.getOrDefault(MeterInfo.ST_SCRAPPED, 0L));
        stats.put("faultRate", faultRate);
        return stats;
    }
}
