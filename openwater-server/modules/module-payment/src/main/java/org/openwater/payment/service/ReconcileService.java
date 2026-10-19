package org.openwater.payment.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.payment.entity.ReconcileRecord;

import java.util.List;

/**
 * 对账服务
 */
public interface ReconcileService extends IService<ReconcileRecord> {

    /**
     * 执行对账（显式批次；空/null 时自动对账扫描已支付账单）
     */
    List<ReconcileRecord> reconcileBatch(List<ReconcileRecord> records);
}
