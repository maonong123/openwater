package org.openwater.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

/**
 * 客户档案（t_customer 列投影；port 自 water-supply-platform/water-data-center 的 Customer）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_customer")
public class Customer extends MpBaseEntity {

    /** 客户状态：0正常 1暂停 2销户 */
    public static final int STATUS_NORMAL = 0;
    public static final int STATUS_SUSPENDED = 1;
    public static final int STATUS_CLOSED = 2;

    /** 客户编号（业务键，uk_customer_no） */
    private String customerNo;

    /** 客户名称 */
    private String customerName;

    /** 电话 */
    private String phone;

    /** 地址 */
    private String address;

    /** 1居民 2单位 */
    private Integer customerType;

    /** 1居民生活 2非居民 3特种 */
    private Integer waterUseType;

    /** 所属公司编码 */
    private String companyCode;

    /** 0正常 1暂停 2销户（与 sys 域 1启用/0停用 语义相反，忠实旧仓） */
    private Integer status;

    /** 备注 */
    private String remark;

    /** 无自动填充（spec §1 决策） */
    private Long createBy;

    /** 无自动填充 */
    private Long updateBy;
}
