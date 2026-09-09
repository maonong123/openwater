package com.water.supply.annotation;

import java.lang.annotation.*;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SysLog {
    /** 操作模块 */
    String module() default "";
    /** 操作描述 */
    String operation() default "";
}
