package com.water.supply.dto;

import lombok.Builder;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Builder
public class UserVO {
    private Long userId;
    private String username;
    private String nickname;
    private String phone;
    private String email;
    private String companyCode;
    private Integer status;
    private String roleKey;
    private LocalDateTime createTime;
}
