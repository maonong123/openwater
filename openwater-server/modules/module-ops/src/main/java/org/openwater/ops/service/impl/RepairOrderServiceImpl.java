package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.openwater.billing.util.Aggregates;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.ops.entity.RepairOrder;
import org.openwater.ops.mapper.RepairOrderMapper;
import org.openwater.ops.service.AlarmService;
import org.openwater.ops.service.RepairOrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 维修工单服务实现。
 * 报警联动：从报警转工单时自动闭环来源报警（备注"已转工单：工单号"）。
 *
 * <p>port 自 water-supply-platform/water-data-center RepairOrderServiceImpl（192 行逐字保真），
 * 差异十条见 plan 2026-10-19 Task 5 差异表（换源/Aggregates→billing 单源/final AlarmService 保留）。
 * 备案（差异#5「尾收敛 PageResult.of(p.getTotal(), current, size, p.getRecords())」）：内联接口块
 * =唯一口径定稿 {@code IPage<RepairOrder>} 契约，PageResult 非其子类型、impl 层收敛不可编译——
 * PageResult.of 收敛落于 controller 层（Task 6 差异#6 / BillingController 先例同款），
 * impl 协变返回 {@code Page<RepairOrder>}（T4 AlarmServiceImpl 446d8ce 同款），PageResult import 相应省略。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RepairOrderServiceImpl extends ServiceImpl<RepairOrderMapper, RepairOrder> implements RepairOrderService {

    /** 导出最大行数（防大库全量加载撑爆堆） */
    public static final int EXPORT_MAX_ROWS = 50_000;

    private static final AtomicLong SEQ = new AtomicLong(System.currentTimeMillis() % 100000);
    private final AlarmService alarmService;

    private static String nextOrderNo() {
        return "WO-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                + String.format("%05d", SEQ.incrementAndGet() % 100000);
    }

    @Override
    public Page<RepairOrder> page(long current, long size, Integer status, Integer orderType, String keyword) {
        LambdaQueryWrapper<RepairOrder> w = new LambdaQueryWrapper<>();
        w.eq(RepairOrder::getDeleted, 0)
                .eq(status != null, RepairOrder::getStatus, status)
                .eq(orderType != null, RepairOrder::getOrderType, orderType)
                .and(StringUtils.hasText(keyword), wr -> wr
                        .like(RepairOrder::getOrderNo, keyword)
                        .or().like(RepairOrder::getTitle, keyword)
                        .or().like(RepairOrder::getHandler, keyword))
                .orderByAsc(RepairOrder::getStatus)
                .orderByDesc(RepairOrder::getPriority)
                .orderByDesc(RepairOrder::getCreateTime);
        return this.page(new Page<>(current, size), w);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RepairOrder create(RepairOrder order, String operator) {
        if (!StringUtils.hasText(order.getTitle())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "工单标题不能为空");
        }
        order.setId(null);
        order.setOrderNo(nextOrderNo());
        order.setStatus(RepairOrder.ST_PENDING);
        order.setDeleted(0);
        if (order.getPriority() == null) order.setPriority(1);
        if (order.getOrderType() == null) order.setOrderType(RepairOrder.TYPE_REPAIR);
        this.save(order);
        // 报警联动闭环
        if (order.getAlarmId() != null) {
            try {
                alarmService.handle(order.getAlarmId(), "已转工单处理：" + order.getOrderNo(),
                        StringUtils.hasText(operator) ? operator : "系统");
            } catch (Exception e) {
                log.warn("联动闭环来源报警失败(不阻断): alarmId={}, err={}", order.getAlarmId(), e.getMessage());
            }
        }
        log.info("工单创建: orderNo={}, alarmId={}", order.getOrderNo(), order.getAlarmId());
        return order;
    }

    @Override
    public RepairOrder dispatch(Long id, String handler, String dispatcher) {
        if (!StringUtils.hasText(handler)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "处理人不能为空");
        }
        RepairOrder order = this.getById(id);
        if (order == null || order.getDeleted() == 1) {
            throw new BusinessException(ResultCode.NOT_FOUND, "工单不存在：" + id);
        }
        if (order.getStatus() != RepairOrder.ST_PENDING) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "仅待派单工单可派单");
        }
        RepairOrder update = new RepairOrder();
        update.setId(id);
        update.setStatus(RepairOrder.ST_PROCESSING);
        update.setHandler(handler);
        update.setDispatcher(StringUtils.hasText(dispatcher) ? dispatcher : "系统");
        update.setDispatchTime(LocalDateTime.now());
        this.updateById(update);
        return this.getById(id);
    }

    @Override
    public RepairOrder finish(Long id, String result) {
        RepairOrder order = this.getById(id);
        if (order == null || order.getDeleted() == 1) {
            throw new BusinessException(ResultCode.NOT_FOUND, "工单不存在：" + id);
        }
        if (order.getStatus() != RepairOrder.ST_PROCESSING) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "仅处理中工单可完成");
        }
        RepairOrder update = new RepairOrder();
        update.setId(id);
        update.setStatus(RepairOrder.ST_FINISHED);
        update.setResult(StringUtils.hasText(result) ? result : "已处理");
        update.setFinishTime(LocalDateTime.now());
        this.updateById(update);
        return this.getById(id);
    }

    @Override
    public Map<String, Object> stats() {
        // 按状态分组计数（SQL 聚合）
        Map<Integer, Long> byStatus = new HashMap<>();
        for (Map<String, Object> r : this.listMaps(new QueryWrapper<RepairOrder>()
                .select("status", "COUNT(*) AS c")
                .eq("deleted", 0)
                .groupBy("status"))) {
            if (r.get("status") != null) {
                byStatus.put((int) Aggregates.asLong(r.get("status")), Aggregates.asLong(r.get("c")));
            }
        }
        long todayNew = this.count(new LambdaQueryWrapper<RepairOrder>()
                .eq(RepairOrder::getDeleted, 0)
                .apply("DATE(create_time) = CURDATE()"));
        Map<String, Object> stats = new HashMap<>();
        stats.put("pending", byStatus.getOrDefault(RepairOrder.ST_PENDING, 0L));
        stats.put("processing", byStatus.getOrDefault(RepairOrder.ST_PROCESSING, 0L));
        stats.put("finished", byStatus.getOrDefault(RepairOrder.ST_FINISHED, 0L));
        stats.put("todayNew", todayNew);
        return stats;
    }

    @Override
    public Map<String, Object> timeliness() {
        // ① 派单：有派单时间的平均派单时长（小时）
        Map<String, Object> d = Aggregates.first(this.listMaps(new QueryWrapper<RepairOrder>()
                .select("COUNT(*) AS dispatched",
                        "IFNULL(AVG(TIMESTAMPDIFF(MINUTE, create_time, dispatch_time)) / 60.0, 0) AS avg_d")
                .eq("deleted", 0)
                .isNotNull("dispatch_time").isNotNull("create_time")));
        long dispatchedCount = Aggregates.asLong(d.get("dispatched"));
        BigDecimal avgDispatchHours = Aggregates.asDecimal(d.get("avg_d"));

        // ② 完成：平均完成时长 + 24h 内完成数
        Map<String, Object> f = Aggregates.first(this.listMaps(new QueryWrapper<RepairOrder>()
                .select("COUNT(*) AS finished",
                        "IFNULL(AVG(TIMESTAMPDIFF(MINUTE, create_time, finish_time)) / 60.0, 0) AS avg_f",
                        "SUM(CASE WHEN TIMESTAMPDIFF(HOUR, create_time, finish_time) <= 24 THEN 1 ELSE 0 END) AS within24")
                .eq("deleted", 0)
                .isNotNull("finish_time").isNotNull("create_time")));
        long finishedCount = Aggregates.asLong(f.get("finished"));
        BigDecimal avgFinishHours = Aggregates.asDecimal(f.get("avg_f"));
        long within24 = Aggregates.asLong(f.get("within24"));
        BigDecimal within24Rate = finishedCount == 0 ? null
                : BigDecimal.valueOf(within24).divide(BigDecimal.valueOf(finishedCount), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP);

        // ③ 超48h未完成（待派单/处理中）
        long over48Unfinished = this.count(new LambdaQueryWrapper<RepairOrder>()
                .eq(RepairOrder::getDeleted, 0)
                .isNotNull(RepairOrder::getStatus).ne(RepairOrder::getStatus, RepairOrder.ST_FINISHED)
                .isNotNull(RepairOrder::getCreateTime)
                .apply("TIMESTAMPDIFF(HOUR, create_time, NOW()) > 48"));

        Map<String, Object> result = new HashMap<>();
        result.put("dispatchedCount", dispatchedCount);
        result.put("avgDispatchHours", avgDispatchHours.setScale(1, RoundingMode.HALF_UP));
        result.put("finishedCount", finishedCount);
        result.put("avgFinishHours", avgFinishHours.setScale(1, RoundingMode.HALF_UP));
        result.put("within24Rate", within24Rate);
        result.put("over48Unfinished", over48Unfinished);
        return result;
    }
}
