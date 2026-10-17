package org.openwater.system.vo;

import java.time.LocalDateTime;

/**
 * 用户出口 VO（控制者裁定 R29：t_sys_user 任一出口不得含 password 字段——
 * 本 record 刻意<b>不声明</b> password 属性，守 Task 14 遗嘱②「先查实体再转 VO」，
 * 旧 port page 在实体上 setPassword(null) 的做法弃用（实体序列化面一次不引入））。
 */
public record UserVO(Long id, Long deptId, String username, String nickname,
                     String mobile, String email, Integer status,
                     LocalDateTime createTime) {
}
