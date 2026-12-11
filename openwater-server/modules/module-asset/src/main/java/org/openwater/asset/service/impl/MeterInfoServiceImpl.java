package org.openwater.asset.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.asset.dto.MeterChangeRequest;
import org.openwater.asset.dto.MeterSaveRequest;
import org.openwater.asset.dto.MeterUpdateRequest;
import org.openwater.asset.entity.MeterChange;
import org.openwater.asset.entity.MeterInfo;
import org.openwater.asset.mapper.MeterChangeMapper;
import org.openwater.asset.mapper.MeterInfoMapper;
import org.openwater.asset.service.MeterInfoService;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.ResultCode;
import org.openwater.web.context.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/**
 * 表务管理服务实现（port 自 water-supply-platform/water-data-center 的
 * MeterInfoServiceImpl，业务逻辑逐字；适配点见 spec §4.2）：
 * <ul>
 *   <li>异常换 BusinessException+ResultCode（旧 ResultCode 同名映射，禁新增枚举）；</li>
 *   <li>分页骨架换 MP Page + PageResult 出口（module-system 式样 R28）；
 *       旧 eq(deleted,0) 由 @TableLogic 自动追加，不再手写；</li>
 *   <li>入参换 DTO record，setter 平射（字符串 hasText、日期/数值 != null 分型，Customer 先例）；</li>
 *   <li>update/updateStatus 载实体再 updateById（乐观锁前提，CustomerServiceImpl 先例），缺失 404；
 *       旧 updateStatus 的 wrapper set 一句话改由 load-update 承担；</li>
 *   <li>changeMeter 状态机逐字：1换表=新表建档在用（copy 旧表 model/manufacturer/caliber/
 *       install_address，install_date=今天，customer_no/company_code 缺省继承旧表）+旧表→3 已拆除；
 *       2维修=旧表→0 在用；3拆表=旧表→4 报废；旧表缺失 404，新表号已存在 409（经 saveMeter 唯一校验）；
 *       operator=SecurityContext username（getCredentials，CustomerApplyServiceImpl 先例；空回退"系统"）；</li>
 *   <li>stats 沿用旧 listMaps SQL group by（COALESCE(status,-1)）单条聚合下推 DB，
 *       键面/故障率口径不变（避免全表载入 JVM 内存计数）。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MeterInfoServiceImpl implements MeterInfoService {

    private final MeterInfoMapper meterInfoMapper;
    private final MeterChangeMapper meterChangeMapper;

    @Override
    public PageResult<MeterInfo> page(long current, long size, String keyword, String companyCode, Integer status) {
        Page<MeterInfo> p = meterInfoMapper.selectPage(new Page<>(current, size),
                Wrappers.<MeterInfo>lambdaQuery()
                        .and(StringUtils.hasText(keyword), wr -> wr
                                .like(MeterInfo::getMeterNo, keyword)
                                .or().like(MeterInfo::getCustomerNo, keyword)
                                .or().like(MeterInfo::getInstallAddress, keyword))
                        .eq(StringUtils.hasText(companyCode), MeterInfo::getCompanyCode, companyCode)
                        .eq(status != null, MeterInfo::getStatus, status)
                        .orderByDesc(MeterInfo::getCreateTime));
        return PageResult.of(p.getTotal(), p.getCurrent(), p.getSize(), p.getRecords());
    }

    @Override
    public MeterInfo saveMeter(MeterSaveRequest req) {
        checkNoUnique(req.meterNo(), null);
        MeterInfo meter = new MeterInfo();
        meter.setMeterNo(req.meterNo());
        meter.setMeterModel(req.meterModel());
        meter.setManufacturer(req.manufacturer());
        meter.setCaliber(req.caliber());
        meter.setInstallDate(req.installDate());
        meter.setInstallAddress(req.installAddress());
        meter.setCustomerNo(req.customerNo());
        meter.setCompanyCode(req.companyCode());
        meter.setRemark(req.remark());
        // 旧 if(status==null) 置 ST_IN_USE；新面 DTO 无 status 入参，新建档恒为在用（spec §4.2）
        meter.setStatus(MeterInfo.ST_IN_USE);
        // 旧 setId(null)/setDeleted(0)：新面新建对象天然无 id，deleted 列默认 0（@TableLogic 承担），不再手写
        meterInfoMapper.insert(meter);
        log.info("新增水表档案: {}", meter.getMeterNo());
        return meter;
    }

    @Override
    public MeterInfo updateMeter(MeterUpdateRequest req) {
        if (req.id() == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "水表ID不能为空");
        }
        MeterInfo meter = meterInfoMapper.selectById(req.id());
        if (meter == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "水表不存在：" + req.id());
        }
        // 旧 updateMeter 全字段更新；新面 patch：字符串 hasText（Customer 先例）、installDate != null
        if (StringUtils.hasText(req.meterNo())) {
            checkNoUnique(req.meterNo(), req.id());
            meter.setMeterNo(req.meterNo());
        }
        if (StringUtils.hasText(req.meterModel())) meter.setMeterModel(req.meterModel());
        if (StringUtils.hasText(req.manufacturer())) meter.setManufacturer(req.manufacturer());
        if (StringUtils.hasText(req.caliber())) meter.setCaliber(req.caliber());
        if (req.installDate() != null) meter.setInstallDate(req.installDate());
        if (StringUtils.hasText(req.installAddress())) meter.setInstallAddress(req.installAddress());
        if (StringUtils.hasText(req.customerNo())) meter.setCustomerNo(req.customerNo());
        if (StringUtils.hasText(req.companyCode())) meter.setCompanyCode(req.companyCode());
        if (StringUtils.hasText(req.remark())) meter.setRemark(req.remark());
        meterInfoMapper.updateById(meter);
        return meterInfoMapper.selectById(req.id());
    }

    private void checkNoUnique(String meterNo, Long excludeId) {
        if (!StringUtils.hasText(meterNo)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "表号不能为空");
        }
        Long count = meterInfoMapper.selectCount(Wrappers.<MeterInfo>lambdaQuery()
                .eq(MeterInfo::getMeterNo, meterNo)
                .ne(excludeId != null, MeterInfo::getId, excludeId));
        if (count > 0) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "表号已存在：" + meterNo);
        }
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        if (status == null || status < MeterInfo.ST_IN_USE || status > MeterInfo.ST_SCRAPPED) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "状态值非法");
        }
        // 旧为 wrapper set 一句话 update；新面载实体 updateById（乐观锁前提），缺失 404（Customer 先例）
        MeterInfo meter = meterInfoMapper.selectById(id);
        if (meter == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "水表不存在：" + id);
        }
        meter.setStatus(status);
        meterInfoMapper.updateById(meter);
        log.info("水表状态更新: id={}, status={}", id, status);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> changeMeter(MeterChangeRequest req) {
        if (req.changeType() == null || req.changeType() < MeterChange.TYPE_REPLACE
                || req.changeType() > MeterChange.TYPE_REMOVE) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "流转类型非法");
        }
        // 旧入参 MeterChange 实体合 DTO record 平射；operator 改内部取 SecurityContext（spec §4.2）
        MeterChange change = new MeterChange();
        change.setChangeType(req.changeType());
        change.setOldMeterNo(req.oldMeterNo());
        change.setNewMeterNo(req.newMeterNo());
        change.setCustomerNo(req.customerNo());
        change.setCompanyCode(req.companyCode());
        change.setReason(req.reason());

        MeterInfo old;
        if (StringUtils.hasText(change.getOldMeterNo())) {
            // 旧 lambdaQuery().one()；唯一键 uk_meter_no 下 selectOne 同语义
            old = meterInfoMapper.selectOne(Wrappers.<MeterInfo>lambdaQuery()
                    .eq(MeterInfo::getMeterNo, change.getOldMeterNo()));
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
            // 新表载体照旧经 saveMeter 统一建档（唯一校验 409 + 默认在用）；customer_no/company_code 缺省继承旧表
            created = saveMeter(new MeterSaveRequest(change.getNewMeterNo(), old.getMeterModel(),
                    old.getManufacturer(), old.getCaliber(), LocalDate.now(), old.getInstallAddress(),
                    StringUtils.hasText(change.getCustomerNo()) ? change.getCustomerNo() : old.getCustomerNo(),
                    StringUtils.hasText(change.getCompanyCode()) ? change.getCompanyCode() : old.getCompanyCode(),
                    null));
            // 旧为 wrapper set update；新面载实体改 status 再 updateById（乐观锁前提，Customer 先例）
            old.setStatus(MeterInfo.ST_REMOVED);
            meterInfoMapper.updateById(old);
        } else if (change.getChangeType() == MeterChange.TYPE_REPAIR) {
            // 维修完成：恢复在用
            old.setStatus(MeterInfo.ST_IN_USE);
            meterInfoMapper.updateById(old);
        } else {
            // 拆表：报废
            old.setStatus(MeterInfo.ST_SCRAPPED);
            meterInfoMapper.updateById(old);
        }

        // 操作人：旧 X-User-Name header 参 → SecurityContext username（空回退"系统"保旧文案）；
        // 旧 setDeleted(0) 由 @TableLogic 承担，不再手写
        change.setOperator(CurrentUser.usernameOr("系统")); // B1-1 收敛 CurrentUser 单源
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
    public PageResult<MeterChange> changes(String customerNo, String meterNo, long current, long size) {
        // P4-A3 分页化：LIMIT 20 硬截断拆除 → selectPage（current/size 默认 1/20，clamp size 1..100）；
        // 返回形态 PageResult 化=R-P4-2 唯一授权例外（唯一消费方=前端 changes.vue 已同步改）；
        // 旧 eq(deleted,0) 由 @TableLogic 自动追加；两键组合口径逐字（spec §4.2：均有值取交集）
        long safeSize = Math.min(Math.max(size, 1), 100);
        Page<MeterChange> p = meterChangeMapper.selectPage(new Page<>(current, safeSize),
                Wrappers.<MeterChange>lambdaQuery()
                        .and(StringUtils.hasText(customerNo) || StringUtils.hasText(meterNo), wr -> {
                            if (StringUtils.hasText(customerNo)) wr.eq(MeterChange::getCustomerNo, customerNo);
                            if (StringUtils.hasText(meterNo)) {
                                wr.or(wr2 -> wr2.eq(MeterChange::getOldMeterNo, meterNo)
                                        .or().eq(MeterChange::getNewMeterNo, meterNo));
                            }
                        })
                        .orderByDesc(MeterChange::getCreateTime));
        return PageResult.of(p.getTotal(), p.getCurrent(), p.getSize(), p.getRecords());
    }

    @Override
    public Map<String, Object> stats() {
        // 单条 GROUP BY 聚合下推 DB，避免旧 selectList(null) 把整张水表台账载入 JVM 做内存计数
        // （水表量随业务线性增长，最终 OOM 风险）；写法对齐 ReportController/Dashboard 的 selectMaps+groupBy 先例。
        // status 为 null 归入 -1 组，与旧 COALESCE(status,-1) 口径一致。
        Map<Integer, Long> byStatus = new HashMap<>();
        long total = 0L;
        for (Map<String, Object> row : meterInfoMapper.selectMaps(Wrappers.<MeterInfo>query()
                .select("COALESCE(status, -1) AS status_key", "COUNT(*) AS cnt")
                .groupBy("status_key"))) {
            long cnt = ((Number) row.get("cnt")).longValue();
            Object key = row.get("status_key");
            int statusKey = key == null ? -1 : ((Number) key).intValue();
            byStatus.merge(statusKey, cnt, Long::sum);
            total += cnt;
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
