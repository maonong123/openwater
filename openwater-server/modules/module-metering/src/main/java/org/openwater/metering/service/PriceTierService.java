package org.openwater.metering.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.metering.entity.WaterPriceTier;

import java.util.List;

/**
 * 阶梯水价配置服务（port 自 water-service-billing PriceTierService；
 * listEnabled/deleteById 为旧 controller 层逻辑归位 Service 的 Step 1 同款增补）。
 */
public interface PriceTierService extends IService<WaterPriceTier> {

    /** 查询启用的阶梯水价档位（按起始水量升序；companyCode 非空时=通用∪该公司专属）。 */
    List<WaterPriceTier> listEnabled(String companyCode);

    /** 逻辑删除档位。 */
    boolean deleteById(Long id);
}
