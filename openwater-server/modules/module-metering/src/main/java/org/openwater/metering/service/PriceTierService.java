package org.openwater.metering.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.metering.entity.WaterPriceTier;

import java.util.List;

/**
 * 阶梯水价配置服务（port 自 water-service-billing PriceTierService；
 * listEnabled/deleteById 为旧 controller 层逻辑归位 Service 的 Step 1 同款增补）。
 */
public interface PriceTierService extends IService<WaterPriceTier> {

    /** 查询阶梯水价档位（按起始水量升序；companyCode 非空时=通用∪该公司专属）。
     *  status=null 仅启用（兼容现行为）；0/1 按值过滤（Phase ④ P4-A2 读扩展，B2-5 收口）。 */
    List<WaterPriceTier> listEnabled(String companyCode, Integer status);

    /** 逻辑删除档位。 */
    boolean deleteById(Long id);
}
