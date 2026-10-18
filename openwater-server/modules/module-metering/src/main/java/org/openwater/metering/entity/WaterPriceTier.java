package org.openwater.metering.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;

/**
 * 阶梯水价配置（t_water_price_tier 列投影；port 自 water-common 的 WaterPriceTier）。
 * 同 scope = companyCode 语义相等（NULL=通用 与具体公司值互不重叠域）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_water_price_tier")
public class WaterPriceTier extends MpBaseEntity {

    /** 0停用 1启用 */
    public static final int STATUS_DISABLED = 0;
    public static final int STATUS_ENABLED = 1;

    /** 档位名:第一档/第二档/第三档 */
    private String tierName;

    /** 起始水量(吨,含) */
    private BigDecimal minTon;

    /** 截止水量(吨,不含),NULL=无上限 */
    private BigDecimal maxTon;

    /** 每吨单价(元) */
    private BigDecimal pricePerTon;

    /** 适用公司编码,NULL=通用 */
    private String companyCode;

    /** 0停用 1启用（DDL DEFAULT 1，与抄表 status DEFAULT 0 对照） */
    private Integer status;
}
