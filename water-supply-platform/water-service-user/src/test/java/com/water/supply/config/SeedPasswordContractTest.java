package com.water.supply.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 回归测试：init.sql 中用户种子数据里的 BCrypt 哈希必须与注释声明的明文口令一致。
 * <p>历史缺陷：种子哈希是无效占位值，导致文档和登录页提示的 admin/admin123、operator/op123
 * 在全新部署后无法登录，而错误信息只显示“用户名或密码错误”。</p>
 */
class SeedPasswordContractTest {

    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();

    @Test
    void seededAdminHashMatchesDocumentedPassword() throws IOException {
        assertSeedPasswordMatches("admin", "admin123");
    }

    @Test
    void seededOperatorHashMatchesDocumentedPassword() throws IOException {
        assertSeedPasswordMatches("operator", "op123");
    }

    /**
     * 从 init.sql 的 {@code t_sys_user} 种子行中取出指定用户名的哈希，并校验其与明文口令匹配。
     */
    private void assertSeedPasswordMatches(String username, String rawPassword) throws IOException {
        String hash = findSeededPasswordHash(username);
        assertTrue(ENCODER.matches(rawPassword, hash),
                "init.sql 中用户 " + username + " 的种子哈希无法通过口令 " + rawPassword
                        + " 校验，会导致全新部署后无法登录");
    }

    private String findSeededPasswordHash(String username) throws IOException {
        Path initSql = locateInitSql();
        List<String> lines = Files.readAllLines(initSql);
        boolean inUserSeedBlock = false;
        for (String line : lines) {
            String trimmed = line.strip();
            if (trimmed.startsWith("INSERT IGNORE INTO `t_sys_user`")) {
                inUserSeedBlock = true;
                continue;
            }
            if (!inUserSeedBlock) {
                continue;
            }
            if (!trimmed.startsWith("(")) {
                break;
            }
            // 形如 (1, 'admin', '$2a$10$...', '超级管理员', ...)：按单引号切分后 [1]=用户名, [3]=哈希
            String[] quoted = trimmed.split("'");
            if (quoted.length >= 4 && username.equals(quoted[1])) {
                return quoted[3];
            }
        }
        fail("init.sql 中未找到用户 " + username + " 的种子密码哈希");
        return null;
    }

    private Path locateInitSql() {
        List<Path> candidates = List.of(
                Path.of("..", "sql", "init.sql"),
                Path.of("sql", "init.sql"),
                Path.of("water-supply-platform", "sql", "init.sql")
        );
        for (Path candidate : candidates) {
            if (Files.exists(candidate)) {
                return candidate;
            }
        }
        fail("未找到 sql/init.sql，已尝试路径：" + candidates);
        return null;
    }
}
