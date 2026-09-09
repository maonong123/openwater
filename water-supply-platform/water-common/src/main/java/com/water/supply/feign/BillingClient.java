package com.water.supply.feign;

import com.water.supply.entity.Bill;
import com.water.supply.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;

/** 账单服务内部调用客户端。 */
@FeignClient(name = "water-service-billing", configuration = { FeignInternalSecretConfig.class, FeignErrorDecoder.class })
public interface BillingClient {

    @PostMapping("/billing/generate")
    Result<?> generate(@RequestBody Bill bill);

    @PostMapping("/billing/settle")
    Result<?> settle(@RequestParam("billNo") String billNo,
                     @RequestParam("paidAmount") BigDecimal paidAmount);

    @PostMapping("/billing/rollback")
    Result<?> rollback(@RequestParam("billNo") String billNo,
                       @RequestParam(value = "refundAmount", required = false) BigDecimal refundAmount);
}
