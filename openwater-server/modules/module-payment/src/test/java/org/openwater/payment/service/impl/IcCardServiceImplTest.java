package org.openwater.payment.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.entity.IcCardTrans;
import org.openwater.payment.mapper.IcCardMapper;
import org.openwater.payment.mapper.IcCardTransMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * IC卡服务单测：旧 2 测逐字带入（D-P4 适配：HttpServletRequest mock 删除）+
 * 红线新测（R-P3 原子余额+同事务流水 before/after 链）。
 * 陷阱预防（spec §9）：lambdaQuery 需 entityClass 反射注入+TableInfo 列缓存。
 * 备案（spec §9 改桩通道）：BaseMapper 3.5.7 insert(T)/insert(Collection&lt;T&gt;) 单参双载对裸 any() 二义
 * 编译不过，never 断言改 typed any(IcCardTrans.class)/any(IcCard.class)——匹配语义不变，产品码零改动。
 * @RedisLock 在纯单测不生效（无切面），锁语义由 Gate 冒烟+Redisson 真库承担。
 */
@ExtendWith(MockitoExtension.class)
class IcCardServiceImplTest {

    @Mock IcCardMapper mapper;
    @Mock IcCardTransMapper transMapper;
    @InjectMocks IcCardServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), IcCard.class);
    }

    @BeforeEach
    void setUp() {
        // 陷阱预防（spec §9）：MP 3.5.7 entityClass 懒解析直注（openCard 查重/getByCardNo/listTransForExport 走 lambdaQuery）
        ReflectionTestUtils.setField(service, "entityClass", IcCard.class);
    }

    @Test
    void consumeRejectsLostCardBeforeChangingBalance() {
        IcCard lost = card();
        lost.setStatus(1);
        when(mapper.selectOne(any())).thenReturn(lost);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.consume("CARD-1", BigDecimal.TEN));
        verify(mapper, never()).update(isNull(), any());
        verify(transMapper, never()).insert(any(IcCardTrans.class));
    }

    @Test
    void rechargeRejectsLostCardBeforeChangingBalance() {
        IcCard lost = card();
        lost.setStatus(1);
        when(mapper.selectOne(any())).thenReturn(lost);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.recharge("CARD-1", BigDecimal.TEN));
        verify(mapper, never()).update(isNull(), any());
        verify(transMapper, never()).insert(any(IcCardTrans.class));
    }

    // ==================== 红线新测（spec §8：R-P3 流水余额一致性） ====================

    @Test
    void rechargeAccumulatesAtomicallyAndWritesTrans() {
        IcCard tradeable = card();
        IcCard after = card();
        after.setBalance(BigDecimal.valueOf(110));
        after.setTotalRecharge(BigDecimal.valueOf(110));
        // selectOne 序列：ensureTradeable 查 / 充值后回查
        when(mapper.selectOne(any())).thenReturn(tradeable, after);
        when(mapper.update(isNull(), any())).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        IcCard result = service.recharge("CARD-1", BigDecimal.TEN);

        assertEquals(0, BigDecimal.valueOf(110).compareTo(result.getBalance()));
        ArgumentCaptor<IcCardTrans> captor = ArgumentCaptor.forClass(IcCardTrans.class);
        verify(transMapper).insert(captor.capture());
        IcCardTrans trans = captor.getValue();
        assertEquals("recharge", trans.getTransType());
        assertEquals(0, BigDecimal.TEN.compareTo(trans.getAmount()));
        assertEquals(0, BigDecimal.valueOf(100).compareTo(trans.getBalanceBefore()));
        assertEquals(0, BigDecimal.valueOf(110).compareTo(trans.getBalanceAfter()));
        assertEquals("IC卡充值", trans.getRemark());
        assertEquals("系统", trans.getOperatorName());
    }

    @Test
    void consumeDeductsConditionallyAndWritesTrans() {
        IcCard tradeable = card();
        IcCard after = card();
        after.setBalance(BigDecimal.valueOf(90));
        when(mapper.selectOne(any())).thenReturn(tradeable, after);
        when(mapper.update(isNull(), any())).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        IcCard result = service.consume("CARD-1", BigDecimal.TEN);

        assertEquals(0, BigDecimal.valueOf(90).compareTo(result.getBalance()));
        ArgumentCaptor<IcCardTrans> captor = ArgumentCaptor.forClass(IcCardTrans.class);
        verify(transMapper).insert(captor.capture());
        IcCardTrans trans = captor.getValue();
        assertEquals("consume", trans.getTransType());
        assertEquals(0, BigDecimal.valueOf(100).compareTo(trans.getBalanceBefore()));
        assertEquals(0, BigDecimal.valueOf(90).compareTo(trans.getBalanceAfter()));
        assertEquals("IC卡扣费", trans.getRemark());
    }

    @Test
    void consumeRejectsInsufficientBalance() {
        IcCard tradeable = card();
        when(mapper.selectOne(any())).thenReturn(tradeable);
        when(mapper.update(isNull(), any())).thenReturn(0);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.consume("CARD-1", BigDecimal.TEN));
        verify(transMapper, never()).insert(any(IcCardTrans.class));
    }

    @Test
    void rechargeRowsZeroThrows() {
        // P5-T3 缺口补齐：充值抢占失败（并发下卡片状态已变/不存在）→ IC_CARD_FAILED 逐字消息，零流水写入
        IcCard tradeable = card();
        when(mapper.selectOne(any())).thenReturn(tradeable);
        when(mapper.update(isNull(), any())).thenReturn(0);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.recharge("CARD-1", BigDecimal.TEN));
        assertEquals("卡片不存在：CARD-1", ex.getMessage());
        verify(transMapper, never()).insert(any(IcCardTrans.class));
    }

    @Test
    void openCardRejectsDuplicateCardNo() {
        when(mapper.selectCount(any())).thenReturn(1L);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        IcCard dup = card();
        assertThrows(BusinessException.class, () -> service.openCard(dup));
        verify(mapper, never()).insert(any(IcCard.class));
    }

    @Test
    void reportLossMarksCardLost() {
        IcCard tradeable = card();
        when(mapper.selectOne(any())).thenReturn(tradeable);
        when(mapper.updateById(any(IcCard.class))).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        IcCard result = service.reportLoss("CARD-1");

        assertEquals(1, result.getStatus());
        verify(transMapper, never()).insert(any(IcCardTrans.class));
    }

    private IcCard card() {
        IcCard card = new IcCard();
        card.setCardNo("CARD-1");
        card.setStatus(0);
        card.setBalance(BigDecimal.valueOf(100));
        card.setTotalRecharge(BigDecimal.valueOf(100));
        card.setDeleted(0);
        return card;
    }
}
