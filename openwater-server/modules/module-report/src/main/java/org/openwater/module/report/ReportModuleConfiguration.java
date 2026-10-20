package org.openwater.module.report;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * module-report 按需启停开关（D-O8）：默认开启；
 * -Dopenwater.modules.report.enabled=false 关停（报表/驾驶舱端点 404）。
 */
@Configuration
@ConditionalOnProperty(name = "openwater.modules.report.enabled", havingValue = "true", matchIfMissing = true)
@ComponentScan("org.openwater.report")
public class ReportModuleConfiguration {
}
