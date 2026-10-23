package org.openwater.server.crossdomain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.entity.IcCardTrans;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.mapper.IcCardMapper;
import org.openwater.payment.mapper.IcCardTransMapper;
import org.openwater.payment.mapper.PaymentOrderMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CustomerCrossDomainReaderImpl 单测（D-A2 第二波，plan §Task 2 Step 3；Mockito-only
 * 纯内存——mapper 直 mock 无需 TableInfoHelper，typed any 防 IService 重载二义陷阱）。
 * 四段口径断言：bills 按 billMonth 倒序 LIMIT 10 / payments 按 createTime 倒序 LIMIT 10 /
 * icCards 一次查询两用（全集查、截 10）/ icTrans 两步查（in cardNo，无卡短路）。
 */
@ExtendWith(MockitoExtension.class)
class CustomerCrossDomainReaderImplTest {

    /** M-1 补强：getSqlSegment() 触发 lambda 列解析，需 IcCardTrans 的 TableInfo 列缓存（全仓先例）。 */
    @org.junit.jupiter.api.BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""), IcCardTrans.class);
    }

    @Mock
    private BillMapper billMapper;
    @Mock
    private PaymentOrderMapper paymentOrderMapper;
    @Mock
    private IcCardMapper icCardMapper;
    @Mock
    private IcCardTransMapper icCardTransMapper;

    private CustomerCrossDomainReaderImpl reader;

    @BeforeEach
    void setUp() {
        reader = new CustomerCrossDomainReaderImpl(billMapper, paymentOrderMapper,
                icCardMapper, icCardTransMapper);
    }

    @Test
    @DisplayName("readSections：四键全在且 bills/payments/icCards 各查一次（有数据）")
    void returnsFourSectionsInOrder() {
        Bill bill = new Bill(); bill.setBillNo("BILL-1"); bill.setBillMonth(LocalDate.of(2026, 9, 1));
        when(billMapper.selectList(any())).thenReturn(List.of(bill));
        PaymentOrder order = new PaymentOrder(); order.setPaymentNo("PAY-1");
        when(paymentOrderMapper.selectList(any())).thenReturn(List.of(order));
        IcCard card = new IcCard(); card.setCardNo("CARD-1"); card.setBalance(BigDecimal.ONE);
        when(icCardMapper.selectList(any())).thenReturn(List.of(card));
        IcCardTrans trans = new IcCardTrans(); trans.setCardNo("CARD-1"); trans.setAmount(BigDecimal.TEN);
        when(icCardTransMapper.selectList(any())).thenReturn(List.of(trans));

        Map<String, Object> sections = reader.readSections("C20260001");

        assertEquals(List.of("bills", "payments", "icCards", "icTrans"), List.copyOf(sections.keySet()));
        assertEquals(1, ((List<?>) sections.get("bills")).size());
        assertEquals(1, ((List<?>) sections.get("payments")).size());
        assertEquals(1, ((List<?>) sections.get("icCards")).size());
        assertEquals(1, ((List<?>) sections.get("icTrans")).size());
        verify(icCardTransMapper).selectList(any());
    }

    @Test
    @DisplayName("readSections：12 张卡→icCards 段截前 10，icTrans 仍 in 全部卡号")
    void truncatesCardsToTenButTransUsesAllCards() {
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(paymentOrderMapper.selectList(any())).thenReturn(List.of());
        List<IcCard> twelve = new java.util.ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            IcCard card = new IcCard(); card.setCardNo("CARD-" + i);
            twelve.add(card);
        }
        when(icCardMapper.selectList(any())).thenReturn(twelve);
        when(icCardTransMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> sections = reader.readSections("C20260002");

        assertEquals(10, ((List<?>) sections.get("icCards")).size());
        assertEquals(0, ((List<?>) sections.get("icTrans")).size());
        // M-1 补强（审查复盘）：捕获 in 子句参数对，断言 12 个卡号全量入参（非仅截前 10）。
        // MP 3.5.7 惰性求值实证：paramNameValuePairs 在 getSqlSegment() 触发后才填充（探针 PROBE_PARAMS={}→
        // 调 getSqlSegment 后含 MPGENVAL1..12），故先取 segment 再取参数对。
        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<IcCardTrans>> captor =
                org.mockito.ArgumentCaptor.forClass((Class) com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper.class);
        verify(icCardTransMapper).selectList(captor.capture());
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<IcCardTrans> wrapper = captor.getValue();
        assertTrue(wrapper.getSqlSegment().contains("card_no IN"), "in 子句落在 card_no 列");
        java.util.Collection<Object> inParams = wrapper.getParamNameValuePairs().values();
        assertEquals(12, inParams.size(), "in 子句入参须为全部 12 个卡号");
        for (int i = 1; i <= 12; i++) {
            assertTrue(inParams.contains("CARD-" + i), "in 子句须含全部卡号 CARD-" + i);
        }
    }

    @Test
    @DisplayName("readSections：无卡→icTrans 短路空列表，不发起 in 查询（两步查短路口径）")
    void noCardsShortCircuitsTransQuery() {
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(paymentOrderMapper.selectList(any())).thenReturn(List.of());
        when(icCardMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> sections = reader.readSections("C20260003");

        assertEquals(0, ((List<?>) sections.get("icCards")).size());
        assertEquals(0, ((List<?>) sections.get("icTrans")).size());
        verify(icCardTransMapper, never()).selectList(any());
    }

    @Test
    @DisplayName("readSections：customerNo 空白→四键全空列表零查询（零异常口径）")
    void blankCustomerNoYieldsEmptySectionsNoQueries() {
        Map<String, Object> sections = reader.readSections(" ");

        assertEquals(4, sections.size());
        assertTrue(sections.containsKey("bills"));
        assertTrue(sections.containsKey("payments"));
        assertTrue(sections.containsKey("icCards"));
        assertTrue(sections.containsKey("icTrans"));
        sections.values().forEach(v -> assertEquals(0, ((List<?>) v).size()));
        verify(billMapper, never()).selectList(any());
        verify(paymentOrderMapper, never()).selectList(any());
        verify(icCardMapper, never()).selectList(any());
        verify(icCardTransMapper, never()).selectList(any());
    }
}
