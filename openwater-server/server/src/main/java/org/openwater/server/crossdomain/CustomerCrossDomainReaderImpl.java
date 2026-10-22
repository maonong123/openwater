package org.openwater.server.crossdomain;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.openwater.asset.service.CustomerCrossDomainReader;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.entity.IcCardTrans;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.mapper.IcCardMapper;
import org.openwater.payment.mapper.IcCardTransMapper;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户 360 跨域只读段 SPI 实现（D-A2 第二波，方案 A：接口在 module-asset、
 * 实现在 server 启动器回装——server 依赖全部 7 模块，可注入 billing/payment
 * mapper 而 asset 零反向依赖，spec §2/§3）。
 *
 * <p>四段口径（对齐 profile 既有五段「eq customerNo + 倒序 + LIMIT 10」）：
 * bills=eq customerNo 按 billMonth 倒序（账单月语义，spec §3 定案备案）；
 * payments=eq customerNo 按 createTime 倒序（PaymentController 实码同款）；
 * icCards=eq customerNo 按 createTime 倒序；icTrans 两步查——无 customerNo 列，
 * 先查该客户全部卡（icCards 段一次查询两用），再 in(cardNo) 按 createTime 倒序
 * （IcCardServiceImpl 流水导出实码同款），无卡短路不发起 in 查询。</p>
 *
 * <p>零异常口径：customerNo 空白→四键全空列表；任何段无数据=空 List 不缺键；
 * 本实现不抛业务异常（SPI 契约见 CustomerCrossDomainReader javadoc）。</p>
 *
 * <p>构造器备案：server pom 无 lombok（既有类零注解），本类取显式构造器——
 * 零依赖变更从严（spec R-D2-3），不引 lombok 偏差。</p>
 */
@Component
public class CustomerCrossDomainReaderImpl implements CustomerCrossDomainReader {

    private static final String LIMIT_10 = "LIMIT 10";

    private final BillMapper billMapper;
    private final PaymentOrderMapper paymentOrderMapper;
    private final IcCardMapper icCardMapper;
    private final IcCardTransMapper icCardTransMapper;

    public CustomerCrossDomainReaderImpl(BillMapper billMapper, PaymentOrderMapper paymentOrderMapper,
                                         IcCardMapper icCardMapper, IcCardTransMapper icCardTransMapper) {
        this.billMapper = billMapper;
        this.paymentOrderMapper = paymentOrderMapper;
        this.icCardMapper = icCardMapper;
        this.icCardTransMapper = icCardTransMapper;
    }

    @Override
    public Map<String, Object> readSections(String customerNo) {
        Map<String, Object> sections = new LinkedHashMap<>();
        List<Bill> bills = StringUtils.hasText(customerNo)
                ? billMapper.selectList(Wrappers.<Bill>lambdaQuery()
                        .eq(Bill::getCustomerNo, customerNo)
                        .orderByDesc(Bill::getBillMonth)
                        .last(LIMIT_10))
                : List.of();
        sections.put("bills", bills);
        List<PaymentOrder> payments = StringUtils.hasText(customerNo)
                ? paymentOrderMapper.selectList(Wrappers.<PaymentOrder>lambdaQuery()
                        .eq(PaymentOrder::getCustomerNo, customerNo)
                        .orderByDesc(PaymentOrder::getCreateTime)
                        .last(LIMIT_10))
                : List.of();
        sections.put("payments", payments);
        // 一次查询两用：全集供 icTrans in(cardNo)，截前 10 供 icCards 段
        List<IcCard> cards = StringUtils.hasText(customerNo)
                ? icCardMapper.selectList(Wrappers.<IcCard>lambdaQuery()
                        .eq(IcCard::getCustomerNo, customerNo)
                        .orderByDesc(IcCard::getCreateTime))
                : List.of();
        sections.put("icCards", cards.size() > 10 ? cards.subList(0, 10) : cards);
        List<IcCardTrans> trans = List.of();
        if (!cards.isEmpty()) {
            List<String> cardNos = cards.stream().map(IcCard::getCardNo).toList();
            trans = icCardTransMapper.selectList(Wrappers.<IcCardTrans>lambdaQuery()
                    .in(IcCardTrans::getCardNo, cardNos)
                    .orderByDesc(IcCardTrans::getCreateTime)
                    .last(LIMIT_10));
        }
        sections.put("icTrans", trans);
        return sections;
    }
}
