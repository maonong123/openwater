package com.water.supply.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.IcCard;
import com.water.supply.entity.IcCardTrans;
import com.water.supply.exception.BusinessException;
import com.water.supply.excel.IcCardTransExcelVO;
import com.water.supply.lock.RedisLock;
import com.water.supply.mapper.IcCardMapper;
import com.water.supply.mapper.IcCardTransMapper;
import com.water.supply.result.ResultCode;
import com.water.supply.service.IcCardService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * IC卡服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IcCardServiceImpl extends ServiceImpl<IcCardMapper, IcCard> implements IcCardService {

    private final IcCardTransMapper icCardTransMapper;
    private final HttpServletRequest httpServletRequest;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @RedisLock(key = "#card.cardNo", prefix = "iccard:open", leaseTime = 5)
    public IcCard openCard(IcCard card) {
        if (card == null || card.getCardNo() == null) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡片信息不完整");
        }
        if (card.getBalance() == null) card.setBalance(BigDecimal.ZERO);
        if (card.getTotalRecharge() == null) card.setTotalRecharge(BigDecimal.ZERO);
        long exists = this.lambdaQuery().eq(IcCard::getCardNo, card.getCardNo()).count();
        if (exists > 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡号已存在：" + card.getCardNo());
        }
        card.setBalance(BigDecimal.ZERO);
        card.setTotalRecharge(BigDecimal.ZERO);
        card.setStatus(0);
        this.save(card);
        return card;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @RedisLock(key = "#cardNo", prefix = "iccard:recharge", leaseTime = 5)
    public IcCard recharge(String cardNo, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "充值金额必须大于0");
        }
        IcCard card = getByCardNo(cardNo);
        if (card.getBalance() == null) card.setBalance(BigDecimal.ZERO);
        if (card.getTotalRecharge() == null) card.setTotalRecharge(BigDecimal.ZERO);
        BigDecimal before = card.getBalance();
        card.setBalance(before.add(amount));
        card.setTotalRecharge(card.getTotalRecharge().add(amount));
        card.setLastRechargeTime(LocalDateTime.now());
        this.updateById(card);
        // 记录资金流水（失败不阻断主流程）
        saveTransQuietly(card, "recharge", amount, before, card.getBalance(), "IC卡充值");
        log.info("IC卡充值成功: cardNo={}, amount={}", cardNo, amount);
        return card;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @RedisLock(key = "#cardNo", prefix = "iccard:consume", leaseTime = 5)
    public IcCard consume(String cardNo, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "消费金额必须大于0");
        }
        IcCard card = getByCardNo(cardNo);
        if (card.getBalance() == null) card.setBalance(BigDecimal.ZERO);
        if (card.getBalance().compareTo(amount) < 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡内余额不足");
        }
        BigDecimal before = card.getBalance();
        card.setBalance(before.subtract(amount));
        this.updateById(card);
        // 记录资金流水（失败不阻断主流程）
        saveTransQuietly(card, "consume", amount, before, card.getBalance(), "IC卡扣费");
        return card;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @RedisLock(key = "#cardNo", prefix = "iccard:loss", leaseTime = 5)
    public IcCard reportLoss(String cardNo) {
        IcCard card = getByCardNo(cardNo);
        if (card.getCardNo() == null) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡片信息不完整");
        }
        if (card.getBalance() == null) card.setBalance(BigDecimal.ZERO);
        if (card.getTotalRecharge() == null) card.setTotalRecharge(BigDecimal.ZERO);
        card.setStatus(1);
        this.updateById(card);
        return card;
    }

    private IcCard getByCardNo(String cardNo) {
        IcCard card = this.lambdaQuery().eq(IcCard::getCardNo, cardNo).one();
        if (card == null) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡片不存在：" + cardNo);
        }
        return card;
    }

    /**
     * 写资金流水，失败仅记录日志，不阻断主流程
     */
    private void saveTransQuietly(IcCard card, String transType, BigDecimal amount,
                                  BigDecimal balanceBefore, BigDecimal balanceAfter, String remark) {
        try {
            IcCardTrans trans = new IcCardTrans();
            trans.setCardNo(card.getCardNo());
            trans.setTransType(transType);
            trans.setAmount(amount);
            trans.setBalanceBefore(balanceBefore);
            trans.setBalanceAfter(balanceAfter);
            trans.setOperatorName(currentOperator());
            trans.setRemark(remark);
            icCardTransMapper.insert(trans);
        } catch (Exception e) {
            log.error("记录IC卡资金流水失败: cardNo={}, transType={}, amount={}", card.getCardNo(), transType, amount, e);
        }
    }

    /**
     * 获取当前操作人：优先取网关透传的 X-User-Name 请求头，取不到用"系统"
     */
    private String currentOperator() {
        String operator = null;
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                operator = attrs.getRequest().getHeader("X-User-Name");
            } else if (httpServletRequest != null) {
                operator = httpServletRequest.getHeader("X-User-Name");
            }
        } catch (Exception e) {
            log.warn("获取当前操作人失败: {}", e.getMessage());
        }
        return (operator == null || operator.isBlank()) ? "系统" : operator;
    }

    @Override
    public List<IcCardTransExcelVO> listTransForExport() {
        List<IcCardTrans> list = icCardTransMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<IcCardTrans>()
                        .orderByDesc(IcCardTrans::getCreateTime));
        java.util.ArrayList<IcCardTransExcelVO> result = new java.util.ArrayList<>(list.size());
        for (IcCardTrans t : list) {
            IcCardTransExcelVO vo = new IcCardTransExcelVO();
            vo.setTransNo(String.valueOf(t.getId()));
            vo.setCardNo(t.getCardNo());
            // 通过 cardNo 关联用户编号
            IcCard card = this.lambdaQuery().eq(IcCard::getCardNo, t.getCardNo()).one();
            vo.setCustomerNo(card != null ? card.getCustomerNo() : null);
            vo.setCustomerName(card != null ? card.getCustomerNo() : "-"); // 表中无 customerName，置占位符
            vo.setTransTypeText("recharge".equals(t.getTransType()) ? "充值" : "扣费");
            vo.setAmount(t.getAmount());
            vo.setBalanceBefore(t.getBalanceBefore());
            vo.setBalanceAfter(t.getBalanceAfter());
            vo.setTransTime(t.getCreateTime());
            vo.setRemark(t.getRemark());
            result.add(vo);
        }
        return result;
    }
}
