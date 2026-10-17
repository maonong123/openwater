package org.openwater.system.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.system.service.PermsLoader;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 方法级权限裁决单测（plan §Task 7 Step 2；Mockito 全 mock 零容器，
 * SecurityContext 为 JDK 静态上下文非遗.bean，用后即清）。
 *
 * <p>控制者裁定 R25/R38 case 集：auth null→false / ROLE_admin 直通 / 非 admin
 * contains→true / missing→false / principal 硬转型语义（Task 15 I-1 已知硬耦合的文档化
 * 断言——非 Long principal 抛 ClassCastException，运行期由「/api/** 全 authenticated」
 * 授权规则 + JwtAuthenticationFilter 契约兜住）。
 */
@ExtendWith(MockitoExtension.class)
class PermissionServiceTest {

    @Mock
    private PermsLoader permsLoader;

    private PermissionService service;

    @BeforeEach
    void setUp() {
        service = new PermissionService(permsLoader);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static void auth(Object principal, String... roles) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, "op01",
                List.of(roles).stream().map(SimpleGrantedAuthority::new).toList()));
    }

    private static final String PERM = "system:user:create";

    @Test
    @DisplayName("无 authentication -> false，且不触碰权限装载")
    void noAuthenticationRejected() {
        assertFalse(service.hasPermi(PERM));
        verifyNoInteractions(permsLoader);
    }

    @Test
    @DisplayName("ROLE_admin 直通 -> true（任意 perm），不查 PermsLoader")
    void adminPassesStraight() {
        auth(1L, "ROLE_admin");
        assertTrue(service.hasPermi("system:menu:delete"));
        verifyNoInteractions(permsLoader);
    }

    @Test
    @DisplayName("非 admin 且 perms 含该码 -> true（按 userId 装载）")
    void nonAdminWithPermAllowed() {
        auth(100L, "ROLE_operator");
        when(permsLoader.permsOf(100L)).thenReturn(List.of("system:user:list", PERM));
        assertTrue(service.hasPermi(PERM));
    }

    @Test
    @DisplayName("非 admin 且 perms 缺该码 -> false")
    void nonAdminWithoutPermRejected() {
        auth(100L, "ROLE_viewer");
        when(permsLoader.permsOf(100L)).thenReturn(List.of("system:user:list"));
        assertFalse(service.hasPermi(PERM));
    }

    @Test
    @DisplayName("principal 非 Long -> ClassCastException（I-1 硬转型契约文档化断言）")
    void principalHardCastIsADocumentedContract() {
        auth("not-a-userid", "ROLE_operator"); // 契约外形态：filter 恒装 Long，此处仅证明硬转型语义
        assertThrows(ClassCastException.class, () -> service.hasPermi(PERM));
    }
}
