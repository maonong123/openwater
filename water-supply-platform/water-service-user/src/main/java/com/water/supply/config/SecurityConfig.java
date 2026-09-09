package com.water.supply.config;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.filter.SaServletFilter;
import cn.dev33.satoken.stp.StpUtil;
import com.water.supply.config.JwtConfig;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Spring Security + JWT 鉴权配置
 * 放行 /user/login、/user/register；其余接口校验 Authorization: Bearer {jwt}
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtConfig jwtConfig;

    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Spring Security 全部放行，鉴权由 Sa-Token Filter + JWT 验证负责
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable());
        return http.build();
    }

    /**
     * Sa-Token 全局过滤器：白名单放行，其余校验 Bearer Token (JWT)
     */
    @Bean
    public SaServletFilter saServletFilter() {
        return new SaServletFilter()
                .addInclude("/**")
                .addExclude("/user/login", "/user/register", "/login", "/register",
                        "/doc.html", "/favicon.ico", "/v3/api-docs/**", "/webjars/**")
                .setAuth(obj -> {
                    String auth = SaHolder.getRequest().getHeader("Authorization");
                    if (auth == null || auth.isBlank()) {
                        // 没带 token 时使用 Sa-Token 会话（兼容已登录场景）
                        StpUtil.checkLogin();
                        return;
                    }
                    String jwt = auth.startsWith("Bearer ") ? auth.substring(7) : auth;
                    Claims claims = jwtConfig.verify(jwt);
                    String userId = claims.getSubject();
                    // JWT 验证成功后登录 Sa-Token 会话，便于 StpUtil API 使用
                    if (!StpUtil.isLogin()) {
                        StpUtil.login(Long.valueOf(userId));
                    }
                });
    }
}