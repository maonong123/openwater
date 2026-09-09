package com.water.supply.feign;

import com.water.supply.entity.MeterReadRecord;
import com.water.supply.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** 抄表服务内部调用客户端。 */
@FeignClient(name = "water-service-meter", configuration = { FeignInternalSecretConfig.class, FeignErrorDecoder.class })
public interface MeterClient {

    @PostMapping("/meter/submit")
    Result<?> submit(@RequestBody MeterReadRecord record);
}
