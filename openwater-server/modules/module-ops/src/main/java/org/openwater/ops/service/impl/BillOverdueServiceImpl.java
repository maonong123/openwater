package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.ops.service.BillOverdueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 账单逾期标记：生成时间超过 30 天且仍未缴纳的账单标记为逾期（旧源逐字）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BillOverdueServiceImpl implements BillOverdueService {

    /** 账单状态：0 未缴 */
    private static final int STATUS_UNPAID = 0;
    /** 账单状态：2 逾期 */
    private static final int STATUS_OVERDUE = 2;
    /** 逾期阈值：30 天 */
    private static final int OVERDUE_DAYS = 30;

    private final BillMapper billMapper;

    @Override
    public int markOverdue() {
        LocalDateTime threshold = LocalDateTime.now().minusDays(OVERDUE_DAYS);
        // 单条 UPDATE 原地标记，避免旧实现先 selectList 再逐条 updateById 的 N+1 写放大；
        // 逻辑删除条件 deleted=0 由 MyBatis-Plus 逻辑删除插件自动追加，与原 selectList 口径一致。
        int count = billMapper.update(null,
                new LambdaUpdateWrapper<Bill>()
                        .set(Bill::getStatus, STATUS_OVERDUE)
                        .eq(Bill::getStatus, STATUS_UNPAID)
                        .lt(Bill::getGenerateTime, threshold));
        log.info("账单逾期标记完成: 标记 {} 条超30天未缴账单为逾期", count);
        return count;
    }
}
