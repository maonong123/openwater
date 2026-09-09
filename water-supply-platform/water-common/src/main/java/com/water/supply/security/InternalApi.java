package com.water.supply.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记接受双鉴权的接口。
 * <p>
 * 被 {@link AuthInterceptor} 识别后，调用方携带有效的
 * {@code X-Internal-Secret} 或已登录的 JWT/Sa-Token 即可访问。
 * 前端可以仅使用 Bearer Token 调用。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface InternalApi {
}
