package org.openwater.system.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 自助改密请求（Phase ④ Task 1 / P4-A1）：PUT /api/system/auth/password 请求体。
 *
 * <p>record 形态沿 {@link LoginRequest}（裁定 R15）定例；@NotBlank 校验走
 * starter-security 传递的 spring-boot-starter-validation（AuthController @Valid
 * 触发，空白 400），服务层另有空白兜底（LoginServiceImpl.changePassword，
 * D-S0-5 同款防 matches(null) IAE）。
 */
public record ChangePasswordRequest(@NotBlank String oldPassword, @NotBlank String newPassword) {
}
