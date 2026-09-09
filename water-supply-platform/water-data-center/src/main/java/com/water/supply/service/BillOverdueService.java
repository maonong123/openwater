package com.water.supply.service;

/**
 * 账单逾期标记服务
 */
public interface BillOverdueService {

    /**
     * 将生成超过 30 天仍未缴纳（status=0）的账单标记为逾期（status=2），
     * @return 本次标记的账单条数
     */
    int markOverdue();
}
