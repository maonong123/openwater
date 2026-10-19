package org.openwater.payment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.common.exception.BusinessException;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.entity.ReconcileRecord;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.openwater.payment.mapper.ReconcileRecordMapper;
import org.openwater.payment.service.ReconcileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * 对账服务实现（旧源逐字 port；跨域读 BillMapper——D-P2 依赖 module-billing）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReconcileServiceImpl extends ServiceImpl<ReconcileRecordMapper, ReconcileRecord>
        implements ReconcileService {

    private final BillMapper billMapper;
    private final PaymentOrderMapper paymentOrderMapper;
    private static final AtomicLong BATCH_SEQ = new AtomicLong(System.currentTimeMillis() % 100000);

    private static String nextBatchNo() {
        return "BATCH-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) +
                String.format("%04d", BATCH_SEQ.incrementAndGet() % 10000);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ReconcileRecord> reconcileBatch(List<ReconcileRecord> records) {
        if (records == null || records.isEmpty()) {
            records = autoReconcile();
        }
        String batchNo = nextBatchNo();
        List<ReconcileRecord> saved = new java.util.ArrayList<>();
        for (ReconcileRecord record : records) {
            BigDecimal bill = record.getBillAmount() == null ? BigDecimal.ZERO : record.getBillAmount();
            BigDecimal paid = record.getPaidAmount() == null ? BigDecimal.ZERO : record.getPaidAmount();
            BigDecimal diff = paid.subtract(bill);
            record.setDiffAmount(diff);
            record.setStatus(diff.compareTo(BigDecimal.ZERO) == 0 ? 1 : 2);
            record.setReconcileTime(LocalDateTime.now());
            record.setBatchNo(batchNo);

            ReconcileRecord existed = null;
            if (record.getBillNo() != null && !record.getBillNo().isBlank()) {
                existed = this.lambdaQuery()
                        .eq(ReconcileRecord::getBillNo, record.getBillNo())
                        .orderByDesc(ReconcileRecord::getId)
                        .last("LIMIT 1")
                        .one();
            }
            if (existed != null) {
                existed.setPaymentNo(record.getPaymentNo());
                existed.setCustomerNo(record.getCustomerNo());
                existed.setCompanyCode(record.getCompanyCode());
                existed.setBillAmount(record.getBillAmount());
                existed.setPaidAmount(record.getPaidAmount());
                existed.setDiffAmount(record.getDiffAmount());
                existed.setStatus(record.getStatus());
                existed.setReconcileTime(record.getReconcileTime());
                existed.setBatchNo(record.getBatchNo());
                this.updateById(existed);
                saved.add(existed);
            } else {
                this.save(record);
                saved.add(record);
            }
        }
        log.info("对账完成，批次号 {}，共 {} 条", batchNo, saved.size());
        return saved;
    }

    /**
     * 自动对账：扫描所有已支付的账单 vs 支付单（pay_status=2 成功）
     */
    private List<ReconcileRecord> autoReconcile() {
        List<Bill> bills = billMapper.selectList(null);
        if (bills == null || bills.isEmpty()) return new ArrayList<>();

        // 跳过近期已一致对账过的账单，避免重复生成对账记录
        java.util.Set<String> reconciled = this.lambdaQuery()
                .eq(ReconcileRecord::getStatus, 1)
                .list().stream()
                .map(ReconcileRecord::getBillNo)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());

        // 取所有支付成功的支付单
        List<PaymentOrder> paidOrders = paymentOrderMapper.selectList(
                new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getPayStatus, 2));
        // 按 billNo 索引
        java.util.Map<String, PaymentOrder> paidByBillNo = paidOrders.stream()
                .filter(p -> p.getBillNo() != null)
                .collect(Collectors.toMap(PaymentOrder::getBillNo, p -> p, (a, b) -> a));

        List<ReconcileRecord> result = new ArrayList<>();
        for (Bill bill : bills) {
            PaymentOrder paid = paidByBillNo.get(bill.getBillNo());
            if (paid == null || reconciled.contains(bill.getBillNo())) continue; // 跳过未支付及已对平的账单
            ReconcileRecord r = new ReconcileRecord();
            r.setBillNo(bill.getBillNo());
            r.setPaymentNo(paid.getPaymentNo());
            r.setCustomerNo(bill.getCustomerNo());
            r.setCompanyCode(bill.getCompanyCode());
            r.setBillAmount(bill.getTotalAmount() == null ? BigDecimal.ZERO : bill.getTotalAmount());
            r.setPaidAmount(paid.getPayAmount() == null ? BigDecimal.ZERO : paid.getPayAmount());
            result.add(r);
        }
        return result;
    }
}
