package org.openwater.system.security;

import lombok.RequiredArgsConstructor;
import org.openwater.system.service.PermsLoader;
import org.openwater.web.context.CurrentUser;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * 方法级权限裁决器（plan §Task 7 样例代码，控制者裁定 R25：除 javadoc 外逐字，不做防御性改造）。
 *
 * <p>使用方式：写端点标注 {@code @PreAuthorize("@ss.hasPermi('system:user:create')")}，
 * @EnableMethodSecurity 由 starter-security SecurityConfig 开启（现盘自证）。
 *
 * <p>Javadoc 注明契约来源（Task 15 I-1 已知硬耦合，控制者裁定 R25）：
 * authentication principal 为 JwtAuthenticationFilter.setAuthentication
 * 装入的 Long(userId)（硬转型 (Long)，principal 其他形态运行时 ClassCastException，
 * 该契约由「/api/** 除 login 白名单外全 authenticated」的授权规则兜住）；authorities
 * 为 {@code ROLE_ + 角色编码}；admin 角色直通所有 perm，其余按 PermsLoader.permsOf
 * 实际装载的权限码（status=1 且 deleted=0 的按钮 perm，SQL 已过滤）判定。
 */
@Service("ss")
@RequiredArgsConstructor
public class PermissionService {
    private final PermsLoader permsLoader;

    /** @PreAuthorize("@ss.hasPermi('system:user:create')") */
    public boolean hasPermi(String perm) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        if (auth.getAuthorities().stream().anyMatch(a -> "ROLE_admin".equals(a.getAuthority()))) return true;
        // P4-B3 收敛 CurrentUser 单源（原 (Long) auth.getPrincipal() 同语义；admin 短路在前不变）
        return permsLoader.permsOf(CurrentUser.userId()).contains(perm);
    }
}
