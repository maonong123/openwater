package org.openwater.billing.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.openwater.billing.entity.Bill;
import org.openwater.common.exception.BusinessException;
import org.openwater.billing.excel.BillExcelVO;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.common.result.ResultCode;
import org.openwater.billing.service.BillingService;
import org.openwater.metering.entity.WaterPriceTier;
import org.openwater.metering.mapper.WaterPriceTierMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 账单服务实现
 *
 * <p>逐字 port 自 water-service-billing（Step 3 spec §6）。@RequiredArgsConstructor 保留旧款：
 * baseMapper 走 ServiceImpl 继承注入（与 T4/T5 构造器注入款型差异备案）；跨模块
 * WaterPriceTierMapper 来自 module-metering（D-B1 单向依赖）。
 * 单号款式 D-B3：BILL-yyyyMMdd+%05d+3 位随机（不改 asset CA 款），uk_bill_no 兜底。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BillingServiceImpl extends ServiceImpl<BillMapper, Bill> implements BillingService {

    /** 导出最大行数（防大库全量加载撑爆堆） */
    static final int EXPORT_MAX_ROWS = 50_000;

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
        // N+1 治理：阶梯水价档按公司编码预加载一次，批量内复用，
        // 不再每条各查一次（原实现 batch×2 次 DB 往返；计费口径与单条一致）
        Map<String, List<WaterPriceTier>> tiersByCompany = preloadTiers(bills);
        for (Bill bill : bills) {
            List<WaterPriceTier> tiers = tiersByCompany.get(tierCacheKey(bill.getCompanyCode()));
            if (bill.getWaterFee() == null && bill.getUsageAmount() != null
                    && bill.getUsageAmount().compareTo(BigDecimal.ZERO) > 0) {
                bill.setWaterFee(calculateTieredWaterFee(bill.getUsageAmount(), bill.getCompanyCode(), tiers));
            }
            generateBill(bill);
        }
        return bills;
    }

    /** 按公司编码分组预加载启用档位；key 归一化，null 与空串同桶，匹配 calculateTieredWaterFee 口径 */
    private Map<String, List<WaterPriceTier>> preloadTiers(List<Bill> bills) {
        Map<String, List<WaterPriceTier>> byCompany = new java.util.HashMap<>();
        for (Bill bill : bills) {
            String key = tierCacheKey(bill.getCompanyCode());
            if (byCompany.containsKey(key)) continue;
            byCompany.put(key, waterPriceTierMapper.selectList(
                    new LambdaQueryWrapper<WaterPriceTier>()
                            .eq(WaterPriceTier::getStatus, 1)
                            .eq(WaterPriceTier::getDeleted, 0)
                            .and(w -> w.isNull(WaterPriceTier::getCompanyCode)
                                    .or().eq(WaterPriceTier::getCompanyCode, bill.getCompanyCode() == null ? "" : bill.getCompanyCode()))
                            .orderByAsc(WaterPriceTier::getMinTon)));
        }
        return byCompany;
    }

    private static String tierCacheKey(String companyCode) {
        return companyCode == null ? "" : companyCode;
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
        // 原子累加核销金额，避免并发/多次部分缴费时 read-modify-write 相互覆盖（R-B2）
        // P5 求值序修正（spec §2.1，MySQL 8 SET 左到右 DB 实证）：status CASE 必须前置于
        // paid_amount 赋值——CASE 内自持旧值判据 IFNULL(paid_amount,0)+amt；若后置则读到
        // 已更新的 paid_amount（等效判据 paid_旧+2×amt≥total），部分核销 amt≥半额即提前置 1
        int rows = baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<Bill>()
                        .eq("bill_no", billNo).eq("deleted", 0)
                        .in("status", 0, 2)
                        .setSql("status = CASE WHEN IFNULL(paid_amount, 0) + {0} >= IFNULL(total_amount, 0) THEN 1 ELSE status END", paidAmount)
                        .setSql("paid_amount = IFNULL(paid_amount, 0) + {0}", paidAmount));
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
        // 按退款金额递减已缴金额（此前清零会抹掉其他支付单的已缴记录）（R-B3）
        // P5 降级规则修正（spec §2.2，Phase ③ 债务台账收口）：回滚后仍未缴清→置 2 逾期
        // （欠费状态，催缴 status in(0,2) 口径衔接）、归零→置 0 未缴、仍缴清→保持 1；
        // CASE 读旧值（前置于 paid 赋值，settle 求值序修正同款）；作废(3)已被上方守卫拦截
        baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<Bill>()
                        .eq("bill_no", billNo).eq("deleted", 0)
                        .setSql("status = CASE WHEN IFNULL(paid_amount, 0) - {0} >= IFNULL(total_amount, 0) THEN 1 WHEN IFNULL(paid_amount, 0) - {0} > 0 THEN 2 ELSE 0 END", amt)
                        .setSql("paid_amount = GREATEST(IFNULL(paid_amount, 0) - {0}, 0)", amt));
        log.info("账单已回滚: billNo={}, refundAmount={}", billNo, amt);
        return this.lambdaQuery().eq(Bill::getBillNo, billNo).one();
    }

    @Override
    public List<BillExcelVO> listForExport(Integer status) {
        List<Bill> list = this.lambdaQuery()
                .eq(status != null, Bill::getStatus, status)
                .orderByDesc(Bill::getGenerateTime)
                .page(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(1, EXPORT_MAX_ROWS))
                .getRecords();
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
     * 阶梯水价计费：按各档位与用量的交集分段计费（R-B5；D-B6：保留 public 且不进接口，测试直调）
     */
    public BigDecimal calculateTieredWaterFee(BigDecimal usage, String companyCode) {
        List<WaterPriceTier> tiers = waterPriceTierMapper.selectList(
                new LambdaQueryWrapper<WaterPriceTier>()
                        .eq(WaterPriceTier::getStatus, 1)
                        .eq(WaterPriceTier::getDeleted, 0)
                        .and(w -> w.isNull(WaterPriceTier::getCompanyCode)
                                .or().eq(WaterPriceTier::getCompanyCode, companyCode == null ? "" : companyCode))
                        .orderByAsc(WaterPriceTier::getMinTon));
        return calculateTieredWaterFee(usage, companyCode, tiers);
    }

    /** 用调用方预加载的档位计费（批量场景避免每条各查一次）；口径与单条一致 */
    private BigDecimal calculateTieredWaterFee(BigDecimal usage, String companyCode, List<WaterPriceTier> tiers) {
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
