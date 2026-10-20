package org.openwater.module.ops;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * module-ops 按需启停开关（D-O8）：默认开启；
 * -Dopenwater.modules.ops.enabled=false 关停（控制器/服务/定时任务全部不再装配）。
 *
 * <p>◆ 前置核查备案（plan Task 8 ◆ 条款）：调度开启由 framework/starter-job
 * SchedulingConfig（@Configuration + @EnableScheduling + ThreadPoolTaskScheduler 承接，
 * server/pom 已依赖 openwater-starter-job 且 app scanBasePackages 含 org.openwater.job），
 * 故本类无需重复标 @EnableScheduling。
 */
@Configuration
@ConditionalOnProperty(name = "openwater.modules.ops.enabled", havingValue = "true", matchIfMissing = true)
@ComponentScan("org.openwater.ops")
public class OpsModuleConfiguration {
}
