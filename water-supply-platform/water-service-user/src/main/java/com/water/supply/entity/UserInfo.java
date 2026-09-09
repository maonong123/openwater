package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("t_sys_user")
public class UserInfo extends BaseEntity {
    private Long userId;
    private String username;
    private String nickname;
    private String phone;
    private String companyCode;
    private Integer status;
}