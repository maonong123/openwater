package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 客户档案（用水户）实体
 */
@Data
@TableName("t_customer")
public class Customer implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 状态: 正常 */
    public static final int STATUS_NORMAL = 0;
    /** 状态: 暂停 */
    public static final int STATUS_SUSPENDED = 1;
    /** 状态: 销户 */
    public static final int STATUS_CLOSED = 2;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 客户编号（唯一） */
    private String customerNo;

    /** 户名 */
    private String customerName;

    /** 联系电话 */
    private String phone;

    /** 用水地址 */
    private String address;

    /** 客户类型:1居民 2单位 */
    private Integer customerType;

    /** 用水性质:1居民生活 2非居民 3特种 */
    private Integer waterUseType;

    /** 所属供水公司 */
    private String companyCode;

    /** 状态:0正常 1暂停 2销户 */
    private Integer status;

    /** 备注 */
    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;

    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
