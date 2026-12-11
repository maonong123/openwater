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
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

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
    @RedisLock(key = "#card.cardNo", prefix = "iccard:open", leaseTime = -1)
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
    @RedisLock(key = "#cardNo", prefix = "iccard:trade", leaseTime = -1)
    public IcCard recharge(String cardNo, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "充值金额必须大于0");
        }
        ensureTradeable(getByCardNo(cardNo));
        // 原子累加余额，避免 read-modify-write 在锁意外失效时丢失更新
        int rows = baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<IcCard>()
                        .eq("card_no", cardNo).eq("deleted", 0).eq("status", 0)
                        .setSql("balance = IFNULL(balance, 0) + {0}", amount)
                        .setSql("total_recharge = IFNULL(total_recharge, 0) + {0}", amount)
                        .set("last_recharge_time", LocalDateTime.now()));
        if (rows == 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡片不存在：" + cardNo);
        }
        IcCard card = getByCardNo(cardNo);
        BigDecimal after = card.getBalance() == null ? BigDecimal.ZERO : card.getBalance();
        // 资金流水与余额同事务强一致：流水写失败必须整体回滚，否则对账永远不平
        saveTrans(card, "recharge", amount, after.subtract(amount), after, "IC卡充值");
        log.info("IC卡充值成功: cardNo={}, amount={}", cardNo, amount);
        return card;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @RedisLock(key = "#cardNo", prefix = "iccard:trade", leaseTime = -1)
    public IcCard consume(String cardNo, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "消费金额必须大于0");
        }
        ensureTradeable(getByCardNo(cardNo));
        // 条件原子扣减：余额不足或卡片不存在时影响行数为 0
        int rows = baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<IcCard>()
                        .eq("card_no", cardNo).eq("deleted", 0).eq("status", 0)
                        .apply("IFNULL(balance, 0) >= {0}", amount)
                        .setSql("balance = IFNULL(balance, 0) - {0}", amount));
        if (rows == 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡内余额不足或卡片不存在");
        }
        IcCard card = getByCardNo(cardNo);
        BigDecimal after = card.getBalance() == null ? BigDecimal.ZERO : card.getBalance();
        // 资金流水与余额同事务强一致：流水写失败必须整体回滚
        saveTrans(card, "consume", amount, after.add(amount), after, "IC卡扣费");
        return card;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @RedisLock(key = "#cardNo", prefix = "iccard:loss", leaseTime = -1)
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

    private IcCard ensureTradeable(IcCard card) {
        if (card.getStatus() == null || card.getStatus() != 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "挂失或无效卡片不可交易：" + card.getCardNo());
        }
        return card;
    }

    /**
     * 写资金流水：与余额更新同事务，失败抛出异常触发整体回滚，保证资金流水强一致
     */
    private void saveTrans(IcCard card, String transType, BigDecimal amount,
                           BigDecimal balanceBefore, BigDecimal balanceAfter, String remark) {
        IcCardTrans trans = new IcCardTrans();
        trans.setCardNo(card.getCardNo());
        trans.setTransType(transType);
        trans.setAmount(amount);
        trans.setBalanceBefore(balanceBefore);
        trans.setBalanceAfter(balanceAfter);
        trans.setOperatorName(currentOperator());
        trans.setRemark(remark);
        icCardTransMapper.insert(trans);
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
        // 一次 IN 查询批量取卡信息，避免逐条流水查询的 N+1
        java.util.Set<String> cardNos = list.stream()
                .map(IcCardTrans::getCardNo)
                .filter(no -> no != null && !no.isBlank())
                .collect(java.util.stream.Collectors.toSet());
        Map<String, IcCard> cardMap = cardNos.isEmpty() ? Map.of()
                : this.lambdaQuery().in(IcCard::getCardNo, cardNos).list().stream()
                        .collect(Collectors.toMap(IcCard::getCardNo, Function.identity(), (a, b) -> a));
        java.util.ArrayList<IcCardTransExcelVO> result = new java.util.ArrayList<>(list.size());
        for (IcCardTrans t : list) {
            IcCardTransExcelVO vo = new IcCardTransExcelVO();
            vo.setTransNo(String.valueOf(t.getId()));
            vo.setCardNo(t.getCardNo());
            IcCard card = cardMap.get(t.getCardNo());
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
