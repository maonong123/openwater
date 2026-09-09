package com.water.supply.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.water.supply.entity.IcCard;
import com.water.supply.excel.IcCardTransExcelVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * IC卡服务
 */
public interface IcCardService extends IService<IcCard> {

    /**
     * 开卡
     */
    IcCard openCard(IcCard card);

    /**
     * 充值
     */
    IcCard recharge(String cardNo, BigDecimal amount);

    /**
     * 扣费（写卡/消费）
     */
    IcCard consume(String cardNo, BigDecimal amount);

    /**
     * 挂失
     */
    IcCard reportLoss(String cardNo);

    /**
     * 导出IC卡资金流水（转为 Excel VO）
     */
    List<IcCardTransExcelVO> listTransForExport();
}
