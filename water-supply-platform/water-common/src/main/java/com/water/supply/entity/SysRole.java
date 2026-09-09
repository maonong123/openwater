package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 系统角色实体
 */
@Data
@TableName("t_sys_role")
public class SysRole implements Serializable {
    private static final long serialVersionUID = 1L;
    private Long id;
    private String roleKey;
    private String roleName;
    private String description;
    private Integer status;
    private java.time.LocalDateTime createTime;
    private java.time.LocalDateTime updateTime;
    private Integer deleted;
}