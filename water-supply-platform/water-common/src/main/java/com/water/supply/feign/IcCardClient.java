package com.water.supply.feign;

import com.water.supply.entity.IcCard;
import com.water.supply.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** IC 卡服务内部调用客户端。 */
@FeignClient(name = "water-service-iccard", configuration = { FeignInternalSecretConfig.class, FeignErrorDecoder.class })
public interface IcCardClient {

    @PostMapping("/iccard/open")
    Result<?> open(@RequestBody IcCard card);
}
