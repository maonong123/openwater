package com.water.supply.feign;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.Map;

/** 用户服务内部调用客户端（角色查询接口预留）。 */
@FeignClient(name = "water-service-user", configuration = { FeignInternalSecretConfig.class, FeignErrorDecoder.class })
public interface UserClient {

    /**
     * 查询当前用户及其角色信息。当前用户服务的 /user/me 响应包含 roleKey；
     * 调用方可按需使用，暂不参与现有业务链路。
     */
    @GetMapping("/user/me")
    Map<String, Object> currentUser();
}
