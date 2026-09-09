package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.RepairOrder;
import com.water.supply.exception.BusinessException;
import com.water.supply.mapper.RepairOrderMapper;
import com.water.supply.result.ResultCode;
import com.water.supply.service.AlarmService;
import com.water.supply.service.RepairOrderService;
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
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RepairOrderServiceImpl extends ServiceImpl<RepairOrderMapper, RepairOrder> implements RepairOrderService {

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
        List<RepairOrder> all = this.lambdaQuery().eq(RepairOrder::getDeleted, 0).list();
        long pending = all.stream().filter(o -> o.getStatus() == RepairOrder.ST_PENDING).count();
        long processing = all.stream().filter(o -> o.getStatus() == RepairOrder.ST_PROCESSING).count();
        long finished = all.stream().filter(o -> o.getStatus() == RepairOrder.ST_FINISHED).count();
        String today = LocalDateTime.now().toLocalDate().toString();
        long todayNew = all.stream()
                .filter(o -> o.getCreateTime() != null && o.getCreateTime().toLocalDate().toString().equals(today))
                .count();
        Map<String, Object> stats = new HashMap<>();
        stats.put("pending", pending);
        stats.put("processing", processing);
        stats.put("finished", finished);
        stats.put("todayNew", todayNew);
        return stats;
    }

    @Override
    public Map<String, Object> timeliness() {
        List<RepairOrder> all = this.lambdaQuery().eq(RepairOrder::getDeleted, 0).list();
        LocalDateTime now = LocalDateTime.now();

        // 平均派单时长（create → dispatch）
        List<RepairOrder> dispatched = all.stream()
                .filter(o -> o.getDispatchTime() != null && o.getCreateTime() != null).toList();
        double avgDispatchHours = dispatched.stream()
                .mapToDouble(o -> java.time.Duration.between(o.getCreateTime(), o.getDispatchTime()).toMinutes() / 60.0)
                .average().orElse(0);

        // 平均完成时长（create → finish）与 24h 完成率
        List<RepairOrder> finished = all.stream()
                .filter(o -> o.getFinishTime() != null && o.getCreateTime() != null).toList();
        double avgFinishHours = finished.stream()
                .mapToDouble(o -> java.time.Duration.between(o.getCreateTime(), o.getFinishTime()).toMinutes() / 60.0)
                .average().orElse(0);
        long within24 = finished.stream()
                .filter(o -> java.time.Duration.between(o.getCreateTime(), o.getFinishTime()).toHours() <= 24)
                .count();
        BigDecimal within24Rate = finished.isEmpty() ? null
                : BigDecimal.valueOf(within24).divide(BigDecimal.valueOf(finished.size()), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP);

        // 超48h未完成（待派单/处理中）
        long over48Unfinished = all.stream()
                .filter(o -> o.getStatus() != null && o.getStatus() != RepairOrder.ST_FINISHED
                        && o.getCreateTime() != null
                        && java.time.Duration.between(o.getCreateTime(), now).toHours() > 48)
                .count();

        Map<String, Object> result = new HashMap<>();
        result.put("dispatchedCount", dispatched.size());
        result.put("avgDispatchHours", BigDecimal.valueOf(avgDispatchHours).setScale(1, RoundingMode.HALF_UP));
        result.put("finishedCount", finished.size());
        result.put("avgFinishHours", BigDecimal.valueOf(avgFinishHours).setScale(1, RoundingMode.HALF_UP));
        result.put("within24Rate", within24Rate);
        result.put("over48Unfinished", over48Unfinished);
        return result;
    }
}
