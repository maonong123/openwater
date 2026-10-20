package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.ops.service.BillOverdueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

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
        List<Bill> bills = billMapper.selectList(
                new LambdaQueryWrapper<Bill>()
                        .eq(Bill::getStatus, STATUS_UNPAID)
                        .lt(Bill::getGenerateTime, threshold));
        int count = 0;
        for (Bill bill : bills) {
            Bill update = new Bill();
            update.setId(bill.getId());
            update.setStatus(STATUS_OVERDUE);
            billMapper.updateById(update);
            count++;
        }
        log.info("账单逾期标记完成: 查询到 {} 条超30天未缴账单, 成功标记 {} 条", bills.size(), count);
        return count;
    }
}
