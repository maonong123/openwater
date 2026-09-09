package com.water.supply.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.water.supply.entity.ReconcileRecord;

import java.util.List;

/**
 * 对账服务
 */
public interface ReconcileService extends IService<ReconcileRecord> {

    /**
     * 执行批内对账（账单 vs 实付，计算差额与一致性）
     */
    List<ReconcileRecord> reconcileBatch(List<ReconcileRecord> records);
}
