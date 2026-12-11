package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
import com.water.supply.util.Aggregates;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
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
        // 一次查出所有已存在的 (type, bizNo) 集合，替代原 4 次按类型全表扫描；
        // 走 uk_type_biz(alarm_type, biz_no) 覆盖索引
        Map<String, Set<String>> existsByType = loadExistingBizNos();
        List<Alarm> toInsert = new ArrayList<>();
        Map<String, Integer> created = new HashMap<>();
        created.put(Alarm.TYPE_METER_ANOMALY, collectMeterAnomaly(existsByType, toInsert));
        created.put(Alarm.TYPE_BILL_OVERDUE, collectBillOverdue(existsByType, toInsert));
        created.put(Alarm.TYPE_RECONCILE_DIFF, collectReconcileDiff(existsByType, toInsert));
        created.put(Alarm.TYPE_IC_LOW_BALANCE, collectIcLowBalance(existsByType, toInsert));
        if (!toInsert.isEmpty()) {
            this.saveBatch(toInsert);
        }
        int total = created.values().stream().mapToInt(Integer::intValue).sum();
        log.info("报警扫描完成: 新增={} 明细={}", total, created);
        return created;
    }

    /** 一次查询所有已存在的报警 (alarmType -> bizNo 集合) */
    private Map<String, Set<String>> loadExistingBizNos() {
        Map<String, Set<String>> map = new HashMap<>();
        for (Alarm a : this.lambdaQuery()
                .select(Alarm::getAlarmType, Alarm::getBizNo)
                .list()) {
            map.computeIfAbsent(a.getAlarmType(), k -> new HashSet<>()).add(a.getBizNo());
        }
        return map;
    }

    /** 抄表异常：用量超历史均值3倍被标记 status=2 的记录 */
    private int collectMeterAnomaly(Map<String, Set<String>> existsByType, List<Alarm> toInsert) {
        List<MeterReadRecord> records = meterReadRecordMapper.selectList(
                new LambdaQueryWrapper<MeterReadRecord>().eq(MeterReadRecord::getStatus, 2));
        Set<String> exists = existsByType.computeIfAbsent(Alarm.TYPE_METER_ANOMALY, k -> new HashSet<>());
        int count = 0;
        for (MeterReadRecord r : records) {
            String bizNo = "MR:" + r.getId();
            // exists.add 返回 false = DB 已有或本批已收集，跳过（防重）
            if (!exists.add(bizNo)) {
                continue;
            }
            Alarm alarm = baseAlarm(Alarm.TYPE_METER_ANOMALY, Alarm.LEVEL_WARN,
                    "抄表数据异常", bizNo, r.getCompanyCode());
            alarm.setContent(String.format("用户 %s(%s) 表号 %s 本期用量 %s，超出历史均值3倍，请复核读数",
                    r.getCustomerName(), r.getCustomerNo(), r.getMeterNo(), r.getUsageAmount()));
            toInsert.add(alarm);
            count++;
        }
        return count;
    }

    /** 账单逾期：出账超过30天仍未缴清 */
    private int collectBillOverdue(Map<String, Set<String>> existsByType, List<Alarm> toInsert) {
        LocalDateTime deadline = LocalDateTime.now().minusDays(BILL_OVERDUE_DAYS);
        List<Bill> bills = billMapper.selectList(
                new LambdaQueryWrapper<Bill>()
                        .in(Bill::getStatus, 0, 2)
                        .lt(Bill::getGenerateTime, deadline));
        Set<String> exists = existsByType.computeIfAbsent(Alarm.TYPE_BILL_OVERDUE, k -> new HashSet<>());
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
            toInsert.add(alarm);
            count++;
        }
        return count;
    }

    /** 对账差异：应实付金额不一致 */
    private int collectReconcileDiff(Map<String, Set<String>> existsByType, List<Alarm> toInsert) {
        List<ReconcileRecord> records = reconcileRecordMapper.selectList(
                new LambdaQueryWrapper<ReconcileRecord>().eq(ReconcileRecord::getStatus, 2));
        Set<String> exists = existsByType.computeIfAbsent(Alarm.TYPE_RECONCILE_DIFF, k -> new HashSet<>());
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
            toInsert.add(alarm);
            count++;
        }
        return count;
    }

    /** IC卡低余额：正常状态卡余额低于预警线 */
    private int collectIcLowBalance(Map<String, Set<String>> existsByType, List<Alarm> toInsert) {
        List<IcCard> cards = icCardMapper.selectList(
                new LambdaQueryWrapper<IcCard>()
                        .eq(IcCard::getStatus, 0)
                        .lt(IcCard::getBalance, IC_LOW_BALANCE_THRESHOLD));
        Set<String> exists = existsByType.computeIfAbsent(Alarm.TYPE_IC_LOW_BALANCE, k -> new HashSet<>());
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
            toInsert.add(alarm);
            count++;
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
        // ① 已闭环报警：平均处理时长 + 24h 内闭环数（SQL 聚合）
        Map<String, Object> h = Aggregates.first(this.listMaps(new QueryWrapper<Alarm>()
                .select("COUNT(*) AS handled",
                        "IFNULL(AVG(TIMESTAMPDIFF(MINUTE, create_time, handle_time)) / 60.0, 0) AS avg_h",
                        "SUM(CASE WHEN TIMESTAMPDIFF(HOUR, create_time, handle_time) <= 24 THEN 1 ELSE 0 END) AS within24")
                .eq("status", 1)
                .isNotNull("handle_time").isNotNull("create_time")));
        long handledCount = Aggregates.asLong(h.get("handled"));
        long within24 = Aggregates.asLong(h.get("within24"));
        BigDecimal within24Rate = handledCount == 0 ? null
                : BigDecimal.valueOf(within24).divide(BigDecimal.valueOf(handledCount), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP);

        // ② 超48h未处理
        long over48Pending = this.count(new LambdaQueryWrapper<Alarm>()
                .eq(Alarm::getStatus, 0)
                .isNotNull(Alarm::getCreateTime)
                .apply("TIMESTAMPDIFF(HOUR, create_time, NOW()) > 48"));

        // ③ 分级别平均处理时长
        Map<Integer, Long> countByLevel = new HashMap<>();
        Map<Integer, BigDecimal> avgByLevel = new HashMap<>();
        for (Map<String, Object> r : this.listMaps(new QueryWrapper<Alarm>()
                .select("level", "COUNT(*) AS c",
                        "IFNULL(AVG(TIMESTAMPDIFF(MINUTE, create_time, handle_time)) / 60.0, 0) AS avg_h")
                .eq("status", 1)
                .isNotNull("handle_time").isNotNull("create_time")
                .isNotNull("level")
                .groupBy("level"))) {
            int level = (int) Aggregates.asLong(r.get("level"));
            countByLevel.put(level, Aggregates.asLong(r.get("c")));
            avgByLevel.put(level, Aggregates.asDecimal(r.get("avg_h")));
        }

        List<Map<String, Object>> byLevel = new java.util.ArrayList<>();
        for (int level : new int[]{Alarm.LEVEL_CRITICAL, Alarm.LEVEL_WARN, Alarm.LEVEL_INFO}) {
            long cnt = countByLevel.getOrDefault(level, 0L);
            Map<String, Object> m = new HashMap<>();
            m.put("level", level);
            m.put("levelName", level == 3 ? "紧急" : level == 2 ? "重要" : "一般");
            m.put("count", cnt);
            m.put("avgHours", cnt == 0 ? null : avgByLevel.get(level).setScale(1, RoundingMode.HALF_UP));
            byLevel.add(m);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("handledCount", handledCount);
        result.put("avgHandleHours", Aggregates.asDecimal(h.get("avg_h")).setScale(1, RoundingMode.HALF_UP));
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
