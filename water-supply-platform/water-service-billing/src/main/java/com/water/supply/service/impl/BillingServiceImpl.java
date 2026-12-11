package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.Bill;
import com.water.supply.entity.WaterPriceTier;
import com.water.supply.exception.BusinessException;
import com.water.supply.excel.BillExcelVO;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.WaterPriceTierMapper;
import com.water.supply.result.ResultCode;
import com.water.supply.service.BillingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 账单服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BillingServiceImpl extends ServiceImpl<BillMapper, Bill> implements BillingService {

    private final WaterPriceTierMapper waterPriceTierMapper;

    private static final AtomicLong BILL_SEQ = new AtomicLong(System.currentTimeMillis() % 100000);

    private static String nextBillNo() {
        // 追加 3 位随机段，降低多实例部署时进程内序列重复造成单号冲突的概率（数据库唯一约束最终兜底）
        return "BILL-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")) +
                String.format("%05d", BILL_SEQ.incrementAndGet() % 100000) +
                String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Bill generateBill(Bill bill) {
        if (bill == null) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单信息不能为空");
        }
        if (bill.getCustomerNo() == null || bill.getCustomerNo().isBlank() || bill.getBillMonth() == null) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单幂等键缺失：用户编号/账单月份不能为空");
        }
        Bill existing = findByNaturalKey(bill);
        if (existing != null) return existing;
        // 若调用方未填水费且提供了用量，则按阶梯水价自动计算
        if (bill.getWaterFee() == null && bill.getUsageAmount() != null
                && bill.getUsageAmount().compareTo(BigDecimal.ZERO) > 0) {
            bill.setWaterFee(calculateTieredWaterFee(bill.getUsageAmount(), bill.getCompanyCode()));
        }
        if (bill.getWaterFee() == null) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "水费不能为空");
        }
        if (bill.getBillNo() == null || bill.getBillNo().isBlank()) {
            bill.setBillNo(nextBillNo());
        }
        BigDecimal total = BigDecimal.ZERO;
        total = total.add(nvl(bill.getWaterFee()));
        total = total.add(nvl(bill.getSewageFee()));
        total = total.add(nvl(bill.getExtraFee()));
        bill.setTotalAmount(total);
        if (bill.getPaidAmount() == null) {
            bill.setPaidAmount(BigDecimal.ZERO);
        }
        bill.setStatus(0);
        bill.setGenerateTime(LocalDateTime.now());
        try {
            this.save(bill);
            log.info("账单生成成功: billNo={}, total={}", bill.getBillNo(), total);
            return bill;
        } catch (DataIntegrityViolationException ex) {
            existing = findByNaturalKey(bill);
            if (existing != null) return existing;
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单保存失败");
        }
    }

    private Bill findByNaturalKey(Bill bill) {
        return baseMapper.selectOne(new QueryWrapper<Bill>()
                .eq("customer_no", bill.getCustomerNo()).eq("bill_month", bill.getBillMonth())
                .eq("deleted", 0));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<Bill> generateBatch(List<Bill> bills) {
        if (bills == null || bills.isEmpty()) {
            return List.of();
        }
        for (Bill bill : bills) {
            generateBill(bill);
        }
        return bills;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Bill settleBill(String billNo, BigDecimal paidAmount) {
        if (paidAmount == null || paidAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "核销金额不能为负");
        }
        Bill bill = this.lambdaQuery().eq(Bill::getBillNo, billNo).one();
        if (bill == null) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单不存在：" + billNo);
        }
        if (bill.getStatus() != null && (bill.getStatus() == 1 || bill.getStatus() == 3)) {
            // 状态 1=已缴清、3=已作废：不可再核销
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单当前状态不可核销：" + billNo);
        }
        BigDecimal paid = bill.getPaidAmount() == null ? BigDecimal.ZERO : bill.getPaidAmount();
        BigDecimal total = bill.getTotalAmount() == null ? BigDecimal.ZERO : bill.getTotalAmount();
        if (paid.add(paidAmount).compareTo(total) > 0) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "核销金额超过应缴金额：" + billNo);
        }
        // 原子累加核销金额，避免并发/多次部分缴费时 read-modify-write 相互覆盖
        int rows = baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<Bill>()
                        .eq("bill_no", billNo).eq("deleted", 0)
                        .in("status", 0, 2)
                        .setSql("paid_amount = IFNULL(paid_amount, 0) + {0}", paidAmount)
                        // 已缴清才置 1；未缴清保持原状态（0=未缴/2=逾期），避免把逾期单错误降级
                        .setSql("status = CASE WHEN IFNULL(paid_amount, 0) + {0} >= IFNULL(total_amount, 0) THEN 1 ELSE status END", paidAmount));
        if (rows == 0) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单状态已变化，请刷新后重试：" + billNo);
        }
        return this.lambdaQuery().eq(Bill::getBillNo, billNo).one();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Bill rollbackBill(String billNo, BigDecimal refundAmount) {
        Bill bill = this.lambdaQuery().eq(Bill::getBillNo, billNo).one();
        if (bill == null) {
            // 账单不存在时保持直接支付场景的兼容语义，由支付侧完成退款记录
            log.warn("回滚账单未找到(按成功处理): billNo={}", billNo);
            return null;
        }
        if (bill.getStatus() != null && bill.getStatus() == 3) {
            // 已作废单不可回滚
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单已作废不可回滚：" + billNo);
        }
        BigDecimal amt = refundAmount == null ? BigDecimal.ZERO : refundAmount;
        // 按退款金额递减已缴金额（此前清零会抹掉其他支付单的已缴记录）
        baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<Bill>()
                        .eq("bill_no", billNo).eq("deleted", 0)
                        .setSql("paid_amount = GREATEST(IFNULL(paid_amount, 0) - {0}, 0)", amt)
                        .setSql("status = CASE WHEN GREATEST(IFNULL(paid_amount, 0) - {0}, 0) >= IFNULL(total_amount, 0) THEN 1 ELSE status END", amt));
        log.info("账单已回滚: billNo={}, refundAmount={}", billNo, amt);
        return this.lambdaQuery().eq(Bill::getBillNo, billNo).one();
    }

    @Override
    public List<BillExcelVO> listForExport(Integer status) {
        List<Bill> list = this.lambdaQuery()
                .eq(status != null, Bill::getStatus, status)
                .orderByDesc(Bill::getGenerateTime)
                .list();
        java.util.ArrayList<BillExcelVO> result = new java.util.ArrayList<>(list.size());
        for (Bill b : list) {
            BillExcelVO vo = new BillExcelVO();
            vo.setBillNo(b.getBillNo());
            vo.setCustomerNo(b.getCustomerNo());
            vo.setCustomerName(b.getCustomerName());
            vo.setCompanyCode(b.getCompanyCode());
            vo.setBillMonth(b.getBillMonth());
            vo.setUsageAmount(b.getUsageAmount());
            vo.setWaterFee(b.getWaterFee());
            vo.setSewageFee(b.getSewageFee());
            vo.setExtraFee(b.getExtraFee());
            vo.setTotalAmount(b.getTotalAmount());
            vo.setPaidAmount(b.getPaidAmount());
            vo.setStatusText(statusText(b.getStatus()));
            vo.setGenerateTime(b.getGenerateTime());
            result.add(vo);
        }
        return result;
    }

    private static String statusText(Integer status) {
        if (status == null) return "-";
        return switch (status) {
            case 0 -> "未缴";
            case 1 -> "已缴";
            case 2 -> "逾期";
            case 3 -> "作废";
            default -> String.valueOf(status);
        };
    }

    /**
     * 阶梯水价计费：按各档位与用量的交集分段计费
     */
    public BigDecimal calculateTieredWaterFee(BigDecimal usage, String companyCode) {
        List<WaterPriceTier> tiers = waterPriceTierMapper.selectList(
                new LambdaQueryWrapper<WaterPriceTier>()
                        .eq(WaterPriceTier::getStatus, 1)
                        .eq(WaterPriceTier::getDeleted, 0)
                        .and(w -> w.isNull(WaterPriceTier::getCompanyCode)
                                .or().eq(WaterPriceTier::getCompanyCode, companyCode == null ? "" : companyCode))
                        .orderByAsc(WaterPriceTier::getMinTon));
        if (tiers.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal fee = BigDecimal.ZERO;
        BigDecimal remaining = usage;
        BigDecimal prevMax = BigDecimal.ZERO;
        for (WaterPriceTier tier : tiers) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) break;
            BigDecimal tierMin = tier.getMinTon() == null ? BigDecimal.ZERO : tier.getMinTon();
            BigDecimal tierMax = tier.getMaxTon(); // null = 无上限
            BigDecimal cap = tierMax == null ? usage : tierMax.min(usage);
            BigDecimal overlap = cap.subtract(prevMax);
            if (overlap.compareTo(BigDecimal.ZERO) > 0) {
                fee = fee.add(overlap.multiply(tier.getPricePerTon()));
                remaining = remaining.subtract(overlap);
            }
            prevMax = tierMax == null ? usage : tierMax;
        }
        return fee.setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
