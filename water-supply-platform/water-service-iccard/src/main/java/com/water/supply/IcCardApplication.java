package com.water.supply;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * IC卡业务服务启动类
 */
@SpringBootApplication
@EnableDiscoveryClient
public class IcCardApplication {

    public static void main(String[] args) {
        SpringApplication.run(IcCardApplication.class, args);
    }
}
