package org.openwater.system;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 临时工具：打印种子账号哈希，执行后把输出粘进 V2__seed.sql，随后本类标 {@code @Disabled}。
 * encoder bean 在登录端点任务（Task 6）才提供，这里直接 new，不带 Spring 上下文。
 */
class PasswordHashPrinter {

    @Test
    @Disabled // 已产出并固化进 V2__seed.sql；保留方法防误重跑随机覆盖
    void print() {
        var e = new BCryptPasswordEncoder();
        System.out.println("HASH_ADMIN123 = " + e.encode("admin123"));
        System.out.println("HASH_123456   = " + e.encode("123456"));
    }
}
