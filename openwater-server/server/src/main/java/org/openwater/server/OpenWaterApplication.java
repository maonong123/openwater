package org.openwater.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// scanBasePackages 必须覆盖常驻根：starter 配置类位于 org.openwater.{common,web,security,data,cache,job,mq}，
// 业务模块 system/asset/metering/billing/payment 逐一枚举；
// ops/report 两模块不在基扫内——由各自 ModuleConfiguration（org.openwater.module.*）按
// openwater.modules.{ops,report}.enabled 开关条件扫描（D-O8 按需启停；matchIfMissing=true 默认启用）。
@SpringBootApplication(scanBasePackages = {"org.openwater.common", "org.openwater.web",
        "org.openwater.security", "org.openwater.data", "org.openwater.cache", "org.openwater.job",
        "org.openwater.mq", "org.openwater.system", "org.openwater.asset", "org.openwater.metering",
        "org.openwater.billing", "org.openwater.payment", "org.openwater.module"})
public class OpenWaterApplication {
    public static void main(String[] args) {
        SpringApplication.run(OpenWaterApplication.class, args);
    }
}
