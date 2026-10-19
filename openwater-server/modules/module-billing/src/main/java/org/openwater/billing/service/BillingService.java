package org.openwater.billing.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.excel.BillExcelVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * 账单服务
 */
public interface BillingService extends IService<Bill> {

    /**
     * 根据抄表记录生成账单
     */
    Bill generateBill(Bill bill);

    /**
     * 批量生成账单
     */
    List<Bill> generateBatch(List<Bill> bills);

    /**
     * 核销/缴费（更新已收金额与状态）
     */
    Bill settleBill(String billNo, BigDecimal paidAmount);

    /**
     * 回滚账单（退款联动）：按退款金额递减已缴金额并重算状态；账单不存在时静默成功返回 null
     */
    Bill rollbackBill(String billNo, BigDecimal refundAmount);

    /**
     * 导出账单列表（转为 Excel VO）
     */
    List<BillExcelVO> listForExport(Integer status);
}
