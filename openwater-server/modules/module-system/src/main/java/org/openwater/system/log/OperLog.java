package org.openwater.system.log;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解（plan §Task 7）：标注写操作端点，OperLogAspect 捕获后经
 * EventPublisher 发 {@link org.openwater.system.log.event.OperLogEvent}，
 * 由 OperLogListener 同步落 t_sys_oper_log。
 *
 * <p>module/action/target 三个属性均为<b>字面量</b>（控制者裁定 R34）：
 * 示例 {@code @OperLog(module = "system", action = "create-user", target = "")}。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OperLog {

    /**
     * 业务模块（如 system）
     */
    String module() default "";

    /**
     * 操作动作（如 create-user / update-user / delete-user）
     */
    String action() default "";

    /**
     * 操作对象说明（字面量）；为空时切面回退「资源 id 或参数摘要」：
     * 方法入参中的 Long（REST 路径 id）取首个序列化（裁 R34 申报点，
     * 不做任意对象 JSON 序列化/脱敏——旧 port 的入参 JSON+脱敏问题不引入）。
     */
    String target() default "";
}
