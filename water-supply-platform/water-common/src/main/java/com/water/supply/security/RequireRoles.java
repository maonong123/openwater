package com.water.supply.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法级角色校验注解。
 * <p>
 * 由 {@link AuthInterceptor} 识别：从已验证 JWT claims 的
 * {@code roleKeys}/{@code roleKey}（或 Sa-Token 会话对应的用户）读取当前角色集合，
 * 与 {@link #value()} 求交集，交集为空时返回 403（code=403，message/msg=没有相关权限）。
 * <p>
 * 若方法同时标注 {@link InternalApi} 且携带有效的 {@code X-Internal-Secret}，
 * 拦截器直接放行，跳过角色校验。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireRoles {

    /**
     * 允许访问本接口的角色标识集合。命中任一角色即可通过。
     */
    String[] value();
}
