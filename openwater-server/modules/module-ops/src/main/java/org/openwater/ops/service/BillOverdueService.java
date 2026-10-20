package org.openwater.ops.service;

/** 账单逾期标记服务。 */
public interface BillOverdueService {

    /** 标记超期未缴账单为逾期，返回标记条数。 */
    int markOverdue();
}
