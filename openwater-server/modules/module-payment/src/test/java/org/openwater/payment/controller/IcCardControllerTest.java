package org.openwater.payment.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.mapper.IcCardTransMapper;
import org.openwater.payment.service.IcCardService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * IC 卡管理端点直测（充值/消费/挂失为影响余额与可用状态的资金类操作）。
 *
 * <p>备案：
 * ① SecurityContext 辅助=文末内嵌 SecurityContextHolderSetup（AlarmControllerTest 同款）。
 * ② controller 纯透传形态（open/recharge/consume/reportLoss 逻辑体逐字在 service）——
 * 直测以 stub 服务返回→透传断言+verify 参数收敛；page/transPage 含 lambdaQuery 无法纯 stub，
 * export 端 EasyExcel 直写 response 流无单测（AlarmControllerTest 同族先例：归 Gate 冒烟覆盖）。
 * ③ 充值/消费/挂失为资金与状态关键操作，异常透传（BusinessException code/message 直透）为回归基线。
 */
class IcCardControllerTest {

    private IcCardController controller;
    private IcCardService icCardService;
    private IcCardTransMapper icCardTransMapper;

    @BeforeEach
    void setUp() {
        icCardService = mock(IcCardService.class);
        icCardTransMapper = mock(IcCardTransMapper.class);
        controller = new IcCardController(icCardService, icCardTransMapper);
        SecurityContextHolderSetup.login(7L, "admin");
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    void openPassesThroughAndReturnsCard() {
        IcCard card = new CardBuilder().cardNo("IC-1").balance(BigDecimal.ZERO).status(IcCard.STATUS_NORMAL).build();
        when(icCardService.openCard(card)).thenReturn(card);

        IcCard data = controller.open(card).getData();

        assertSame(card, data);
        verify(icCardService).openCard(card);
    }

    @Test
    void rechargePassesCardNoAndAmount() {
        IcCard card = new CardBuilder().cardNo("IC-1").balance(BigDecimal.TEN).status(IcCard.STATUS_NORMAL).build();
        when(icCardService.recharge("IC-1", BigDecimal.TEN)).thenReturn(card);

        IcCard data = controller.recharge("IC-1", BigDecimal.TEN).getData();

        assertEquals("IC-1", data.getCardNo());
        assertEquals(0, BigDecimal.TEN.compareTo(data.getBalance()));
        verify(icCardService).recharge("IC-1", BigDecimal.TEN);
    }

    @Test
    void rechargeRejectsLostCardAndPassesThrough() {
        when(icCardService.recharge("IC-LOST", BigDecimal.TEN))
                .thenThrow(new BusinessException(ResultCode.IC_CARD_FAILED, "挂失卡不可充值"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.recharge("IC-LOST", BigDecimal.TEN));

        assertEquals(ResultCode.IC_CARD_FAILED.getCode(), ex.getCode());
        assertEquals("挂失卡不可充值", ex.getMessage());
        verify(icCardService).recharge("IC-LOST", BigDecimal.TEN);
    }

    @Test
    void consumePassesCardNoAndAmount() {
        IcCard card = new CardBuilder().cardNo("IC-1").balance(BigDecimal.ONE).status(IcCard.STATUS_NORMAL).build();
        when(icCardService.consume("IC-1", BigDecimal.ONE)).thenReturn(card);

        IcCard data = controller.consume("IC-1", BigDecimal.ONE).getData();

        assertEquals("IC-1", data.getCardNo());
        verify(icCardService).consume("IC-1", BigDecimal.ONE);
    }

    @Test
    void consumeRejectsInsufficientBalanceAndPassesThrough() {
        when(icCardService.consume("IC-BROKE", BigDecimal.TEN))
                .thenThrow(new BusinessException(ResultCode.IC_CARD_FAILED, "余额不足"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.consume("IC-BROKE", BigDecimal.TEN));

        assertEquals(ResultCode.IC_CARD_FAILED.getCode(), ex.getCode());
        assertEquals("余额不足", ex.getMessage());
        verify(icCardService).consume("IC-BROKE", BigDecimal.TEN);
    }

    @Test
    void reportLossPassesCardNo() {
        IcCard card = new CardBuilder().cardNo("IC-1").status(IcCard.STATUS_LOST).build();
        when(icCardService.reportLoss("IC-1")).thenReturn(card);

        IcCard data = controller.reportLoss("IC-1").getData();

        assertEquals(IcCard.STATUS_LOST, data.getStatus());
        verify(icCardService).reportLoss("IC-1");
    }

    @Test
    void reportLossRejectsUnknownCardAndPassesThrough() {
        when(icCardService.reportLoss("IC-404"))
                .thenThrow(new BusinessException(ResultCode.NOT_FOUND, "IC卡不存在：IC-404"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.reportLoss("IC-404"));

        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertEquals("IC卡不存在：IC-404", ex.getMessage());
        verify(icCardService).reportLoss("IC-404");
    }

    /**
     * 测试数据构造（减少 new+set 样板）。
     */
    private static final class CardBuilder {
        private final IcCard card = new IcCard();

        CardBuilder cardNo(String cardNo) {
            card.setCardNo(cardNo);
            return this;
        }

        CardBuilder balance(BigDecimal balance) {
            card.setBalance(balance);
            return this;
        }

        CardBuilder status(int status) {
            card.setStatus(status);
            return this;
        }

        IcCard build() {
            return card;
        }
    }

    /**
     * SecurityContext 测试桩（备案①）。
     */
    private static final class SecurityContextHolderSetup {

        private SecurityContextHolderSetup() {
        }

        static void login(long userId, String username) {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(userId, username, List.of()));
        }

        static void clear() {
            SecurityContextHolder.clearContext();
        }
    }
}
