package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.Alarm;
import com.water.supply.entity.Bill;
import com.water.supply.entity.IcCard;
import com.water.supply.entity.MeterReadRecord;
import com.water.supply.entity.ReconcileRecord;
import com.water.supply.entity.SysUser;
import com.water.supply.mapper.AlarmMapper;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.IcCardMapper;
import com.water.supply.mapper.MeterReadRecordMapper;
import com.water.supply.mapper.ReconcileRecordMapper;
import com.water.supply.mapper.SysUserMapper;
import com.water.supply.service.AlarmService;
import com.water.supply.service.UserRoleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 统一报警服务实现：
 * 扫描四类业务域（抄表异常/账单逾期/对账差异/IC卡低余额），
 * 按 (alarm_type, biz_no) 去重后写入 t_alarm，处理闭环由 /alarm/handle 完成。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlarmServiceImpl extends ServiceImpl<AlarmMapper, Alarm> implements AlarmService {

    /** IC卡低余额预警线（元） */
    private static final BigDecimal IC_LOW_BALANCE_THRESHOLD = BigDecimal.TEN;
    /** 账单逾期天数 */
    private static final int BILL_OVERDUE_DAYS = 30;

    private final MeterReadRecordMapper meterReadRecordMapper;
    private final BillMapper billMapper;
    private final ReconcileRecordMapper reconcileRecordMapper;
    private final IcCardMapper icCardMapper;
    private final SysUserMapper sysUserMapper;
    private final UserRoleService userRoleService;

    @Override
    public Page<Alarm> page(long current, long size, String alarmType, Integer level, Integer status) {
        LambdaQueryWrapper<Alarm> w = new LambdaQueryWrapper<>();
        w.eq(alarmType != null && !alarmType.isBlank(), Alarm::getAlarmType, alarmType)
                .eq(level != null, Alarm::getLevel, level)
                .eq(status != null, Alarm::getStatus, status)
                .orderByAsc(Alarm::getStatus)
                .orderByDesc(Alarm::getLevel)
                .orderByDesc(Alarm::getCreateTime);
        Page<Alarm> result = this.page(new Page<>(current, size), w);
        enrichHandlerRole(result.getRecords());
        return result;
    }

    /**
     * 为处理人填充职位（handlerRole），供前端列表展示
     */
    private void enrichHandlerRole(List<Alarm> alarms) {
        List<String> names = alarms.stream()
                .map(Alarm::getHandler)
                .filter(h -> StringUtils.hasText(h) && !"系统".equals(h))
                .distinct()
                .toList();
        if (names.isEmpty()) {
            return;
        }
        Map<String, Long> userIdByName = sysUserMapper.selectList(
                        new LambdaQueryWrapper<SysUser>().in(SysUser::getUsername, names)).stream()
                .collect(Collectors.toMap(SysUser::getUsername, SysUser::getId, (a, b) -> a));
        Map<Long, String> roleByUserId = userRoleService.roleNamesByUserId();
        for (Alarm alarm : alarms) {
            if (!StringUtils.hasText(alarm.getHandler())) {
                continue;
            }
            Long userId = userIdByName.get(alarm.getHandler());
            if (userId != null) {
                alarm.setHandlerRole(roleByUserId.get(userId));
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Integer> scan() {
        Map<String, Integer> created = new HashMap<>();
        created.put(Alarm.TYPE_METER_ANOMALY, scanMeterAnomaly());
        created.put(Alarm.TYPE_BILL_OVERDUE, scanBillOverdue());
        created.put(Alarm.TYPE_RECONCILE_DIFF, scanReconcileDiff());
        created.put(Alarm.TYPE_IC_LOW_BALANCE, scanIcLowBalance());
        int total = created.values().stream().mapToInt(Integer::intValue).sum();
        log.info("报警扫描完成: 新增={} 明细={}", total, created);
        return created;
    }

    /** 抄表异常：用量超历史均值3倍被标记 status=2 的记录 */
    private int scanMeterAnomaly() {
        List<MeterReadRecord> records = meterReadRecordMapper.selectList(
                new LambdaQueryWrapper<MeterReadRecord>().eq(MeterReadRecord::getStatus, 2));
        Set<String> exists = existingBizNos(Alarm.TYPE_METER_ANOMALY);
        int count = 0;
        for (MeterReadRecord r : records) {
            String bizNo = "MR:" + r.getId();
            if (!exists.add(bizNo)) {
                continue;
            }
            Alarm alarm = baseAlarm(Alarm.TYPE_METER_ANOMALY, Alarm.LEVEL_WARN,
                    "抄表数据异常", bizNo, r.getCompanyCode());
            alarm.setContent(String.format("用户 %s(%s) 表号 %s 本期用量 %s，超出历史均值3倍，请复核读数",
                    r.getCustomerName(), r.getCustomerNo(), r.getMeterNo(), r.getUsageAmount()));
            count += insertIfAbsent(alarm);
        }
        return count;
    }

    /** 账单逾期：出账超过30天仍未缴清 */
    private int scanBillOverdue() {
        LocalDateTime deadline = LocalDateTime.now().minusDays(BILL_OVERDUE_DAYS);
        List<Bill> bills = billMapper.selectList(
                new LambdaQueryWrapper<Bill>()
                        .in(Bill::getStatus, 0, 2)
                        .lt(Bill::getGenerateTime, deadline));
        Set<String> exists = existingBizNos(Alarm.TYPE_BILL_OVERDUE);
        int count = 0;
        for (Bill b : bills) {
            String bizNo = "BILL:" + b.getBillNo();
            if (!exists.add(bizNo)) {
                continue;
            }
            Alarm alarm = baseAlarm(Alarm.TYPE_BILL_OVERDUE, Alarm.LEVEL_WARN,
                    "账单逾期未缴", bizNo, b.getCompanyCode());
            alarm.setContent(String.format("账单 %s（用户 %s）出账于 %s，应收 %s 元已逾期 %d 天未缴清",
                    b.getBillNo(), b.getCustomerName(), b.getGenerateTime() == null ? "-" : b.getGenerateTime().toLocalDate(),
                    b.getTotalAmount(), BILL_OVERDUE_DAYS));
            count += insertIfAbsent(alarm);
        }
        return count;
    }

    /** 对账差异：应实付金额不一致 */
    private int scanReconcileDiff() {
        List<ReconcileRecord> records = reconcileRecordMapper.selectList(
                new LambdaQueryWrapper<ReconcileRecord>().eq(ReconcileRecord::getStatus, 2));
        Set<String> exists = existingBizNos(Alarm.TYPE_RECONCILE_DIFF);
        int count = 0;
        for (ReconcileRecord r : records) {
            String bizNo = "RC:" + r.getId();
            if (!exists.add(bizNo)) {
                continue;
            }
            Alarm alarm = baseAlarm(Alarm.TYPE_RECONCILE_DIFF, Alarm.LEVEL_CRITICAL,
                    "对账金额不一致", bizNo, r.getCompanyCode());
            alarm.setContent(String.format("账单 %s 应付 %s 元 / 实付 %s 元，差额 %s 元，请核查支付流水",
                    r.getBillNo(), r.getBillAmount(), r.getPaidAmount(), r.getDiffAmount()));
            count += insertIfAbsent(alarm);
        }
        return count;
    }

    /** IC卡低余额：正常状态卡余额低于预警线 */
    private int scanIcLowBalance() {
        List<IcCard> cards = icCardMapper.selectList(
                new LambdaQueryWrapper<IcCard>()
                        .eq(IcCard::getStatus, 0)
                        .lt(IcCard::getBalance, IC_LOW_BALANCE_THRESHOLD));
        Set<String> exists = existingBizNos(Alarm.TYPE_IC_LOW_BALANCE);
        int count = 0;
        for (IcCard c : cards) {
            String bizNo = "IC:" + c.getCardNo();
            if (!exists.add(bizNo)) {
                continue;
            }
            Alarm alarm = baseAlarm(Alarm.TYPE_IC_LOW_BALANCE, Alarm.LEVEL_INFO,
                    "IC卡余额不足", bizNo, c.getCompanyCode());
            alarm.setContent(String.format("卡号 %s（用户 %s）当前余额 %s 元，低于 %s 元预警线，建议提醒充值",
                    c.getCardNo(), c.getCustomerNo(), c.getBalance(), IC_LOW_BALANCE_THRESHOLD));
            count += insertIfAbsent(alarm);
        }
        return count;
    }

    private Alarm baseAlarm(String type, int level, String title, String bizNo, String companyCode) {
        Alarm alarm = new Alarm();
        alarm.setAlarmType(type);
        alarm.setLevel(level);
        alarm.setTitle(title);
        alarm.setBizNo(bizNo);
        alarm.setCompanyCode(companyCode);
        alarm.setStatus(0);
        return alarm;
    }

    /** 唯一键兜底：冲突时不抛异常仅跳过 */
    private int insertIfAbsent(Alarm alarm) {
        try {
            return this.save(alarm) ? 1 : 0;
        } catch (Exception e) {
            log.debug("报警已存在，跳过: type={}, bizNo={}", alarm.getAlarmType(), alarm.getBizNo());
            return 0;
        }
    }

    /** 查询该类型下已存在的 bizNo 集合 */
    private Set<String> existingBizNos(String alarmType) {
        List<Alarm> alarms = this.lambdaQuery()
                .select(Alarm::getBizNo)
                .eq(Alarm::getAlarmType, alarmType)
                .list();
        Set<String> set = new HashSet<>();
        for (Alarm a : alarms) {
            set.add(a.getBizNo());
        }
        return set;
    }

    @Override
    public Map<String, Object> unhandledStats() {
        Map<String, Object> stats = new HashMap<>();
        long total = this.lambdaQuery().eq(Alarm::getStatus, 0).count();
        stats.put("total", total);
        Map<String, Long> byType = new HashMap<>();
        for (String type : List.of(Alarm.TYPE_METER_ANOMALY, Alarm.TYPE_BILL_OVERDUE,
                Alarm.TYPE_RECONCILE_DIFF, Alarm.TYPE_IC_LOW_BALANCE)) {
            byType.put(type, this.lambdaQuery().eq(Alarm::getAlarmType, type).eq(Alarm::getStatus, 0).count());
        }
        stats.put("byType", byType);
        return stats;
    }

    @Override
    public Map<String, Object> timeliness() {
        List<Alarm> all = this.lambdaQuery().list();
        LocalDateTime now = LocalDateTime.now();
        // 已闭环且有完整时间戳的报警
        List<Alarm> handled = all.stream()
                .filter(a -> a.getStatus() != null && a.getStatus() == 1
                        && a.getHandleTime() != null && a.getCreateTime() != null)
                .toList();
        double avgHandleHours = handled.stream()
                .mapToDouble(a -> java.time.Duration.between(a.getCreateTime(), a.getHandleTime()).toMinutes() / 60.0)
                .average().orElse(0);
        long within24 = handled.stream()
                .filter(a -> java.time.Duration.between(a.getCreateTime(), a.getHandleTime()).toHours() <= 24)
                .count();
        BigDecimal within24Rate = handled.isEmpty() ? null
                : BigDecimal.valueOf(within24).divide(BigDecimal.valueOf(handled.size()), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP);
        long over48Pending = all.stream()
                .filter(a -> a.getStatus() != null && a.getStatus() == 0
                        && a.getCreateTime() != null
                        && java.time.Duration.between(a.getCreateTime(), now).toHours() > 48)
                .count();

        // 分级别平均处理时长
        List<Map<String, Object>> byLevel = new java.util.ArrayList<>();
        for (int level : new int[]{Alarm.LEVEL_CRITICAL, Alarm.LEVEL_WARN, Alarm.LEVEL_INFO}) {
            List<Alarm> lv = handled.stream().filter(a -> a.getLevel() != null && a.getLevel() == level).toList();
            Map<String, Object> m = new HashMap<>();
            m.put("level", level);
            m.put("levelName", level == 3 ? "紧急" : level == 2 ? "重要" : "一般");
            m.put("count", lv.size());
            m.put("avgHours", lv.isEmpty() ? null
                    : BigDecimal.valueOf(lv.stream()
                            .mapToDouble(a -> java.time.Duration.between(a.getCreateTime(), a.getHandleTime()).toMinutes() / 60.0)
                            .average().orElse(0)).setScale(1, RoundingMode.HALF_UP));
            byLevel.add(m);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("handledCount", handled.size());
        result.put("avgHandleHours", BigDecimal.valueOf(avgHandleHours).setScale(1, RoundingMode.HALF_UP));
        result.put("within24Rate", within24Rate);
        result.put("over48Pending", over48Pending);
        result.put("byLevel", byLevel);
        return result;
    }

    @Override
    public Alarm handle(Long id, String remark, String handler) {
        Alarm alarm = this.getById(id);
        if (alarm == null) {
            throw new com.water.supply.exception.BusinessException(
                    com.water.supply.result.ResultCode.NOT_FOUND, "报警记录不存在：" + id);
        }
        Alarm update = new Alarm();
        update.setId(id);
        update.setStatus(1);
        update.setHandler(handler);
        update.setHandleRemark(remark);
        update.setHandleTime(LocalDateTime.now());
        this.updateById(update);
        alarm.setStatus(1);
        alarm.setHandler(handler);
        alarm.setHandleRemark(remark);
        alarm.setHandleTime(update.getHandleTime());
        return alarm;
    }
}
