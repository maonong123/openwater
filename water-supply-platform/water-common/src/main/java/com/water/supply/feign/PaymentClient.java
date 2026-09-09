package com.water.supply.feign;

import com.water.supply.entity.PaymentOrder;
import com.water.supply.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** 支付服务内部调用客户端。 */
@FeignClient(name = "water-service-payment", configuration = { FeignInternalSecretConfig.class, FeignErrorDecoder.class })
public interface PaymentClient {

    @PostMapping("/payment/create")
    Result<?> create(@RequestBody PaymentOrder order);
}
