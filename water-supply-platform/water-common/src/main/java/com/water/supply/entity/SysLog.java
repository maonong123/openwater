package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 系统操作日志实体
 */
@Data
@TableName("t_sys_log")
public class SysLog implements Serializable {
    private static final long serialVersionUID = 1L;
    private Long id;
    private String module;
    private String operation;
    private String method;
    private String requestMethod;
    private String requestUrl;
    private String requestParams;
    private String responseData;
    private Long operatorId;
    private String operatorName;
    private String ip;
    private Long costTime;
    private Integer status;
    private String errorMsg;
    private LocalDateTime createTime;
    private Integer deleted;
}