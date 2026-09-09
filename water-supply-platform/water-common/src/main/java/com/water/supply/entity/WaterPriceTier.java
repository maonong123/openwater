package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 阶梯水价配置实体
 */
@Data
@TableName("t_water_price_tier")
public class WaterPriceTier {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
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
    /** 0停用 1启用 */
    private Integer status;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
