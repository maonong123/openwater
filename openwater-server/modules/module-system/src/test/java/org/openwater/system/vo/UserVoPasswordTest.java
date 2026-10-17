package org.openwater.system.vo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R29 出口 tripwire（控制者裁定 R38 允许的 ≤1 个新增 case，申报）：UserVO 任何出口
 * 不得携带 password 字段——Task 14 遗嘱②「先查实体再转 VO（不含 password）」的
 * 回归防线（出口字段面被人误加 password 时本测即红）。
 */
class UserVoPasswordTest {

    @Test
    @DisplayName("UserVO 不声明 password 字段（出口=8 字段面）；SysUser 实体仍持密码列")
    void voMustNotExposePassword() {
        String[] voFields = Arrays.stream(UserVO.class.getDeclaredFields())
                .map(Field::getName).toArray(String[]::new);
        assertNotNull(voFields);
        assertTrue(voFields.length != 0, "出口 VO 字段面不应为空");
        for (String field : voFields) {
            assertTrue(!"password".equalsIgnoreCase(field),
                    "UserVO 不得携带 password 字段（R29）：发现 " + field);
        }
        // 对照：出口 VO 的字段面即 id/deptId/username/nickname/mobile/email/status/createTime
        assertEquals(8, voFields.length);

        // 对照组：实体仍持 password（证明断言测在真实对照面，不是空巧合）
        assertTrue(Arrays.stream(org.openwater.system.entity.SysUser.class.getDeclaredFields())
                .anyMatch(f -> "password".equals(f.getName())));
    }
}
