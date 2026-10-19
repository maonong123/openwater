package org.openwater.payment.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.excel.IcCardTransExcelVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * IC卡服务
 */
public interface IcCardService extends IService<IcCard> {

    /**
     * 开卡（卡号查重）
     */
    IcCard openCard(IcCard card);

    /**
     * 充值（原子累加+同事务流水）
     */
    IcCard recharge(String cardNo, BigDecimal amount);

    /**
     * 扣费（条件原子扣减+同事务流水）
     */
    IcCard consume(String cardNo, BigDecimal amount);

    /**
     * 挂失
     */
    IcCard reportLoss(String cardNo);

    /**
     * 导出流水（IN 批量取卡防 N+1）
     */
    List<IcCardTransExcelVO> listTransForExport();
}
