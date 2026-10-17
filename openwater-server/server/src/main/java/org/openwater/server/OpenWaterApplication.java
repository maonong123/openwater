package org.openwater.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// scanBasePackages 必须覆盖 org.openwater 全根：starter-web/security/data/cache/mq/job 的配置类
// 位于 org.openwater.*（不在 org.openwater.server 下），裸 @SpringBootApplication 会静默漏扫（评审 follow-up）。
@SpringBootApplication(scanBasePackages = "org.openwater")
public class OpenWaterApplication {
    public static void main(String[] args) {
        SpringApplication.run(OpenWaterApplication.class, args);
    }
}
