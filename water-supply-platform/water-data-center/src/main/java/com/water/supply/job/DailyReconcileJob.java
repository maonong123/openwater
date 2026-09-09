package com.water.supply.job;

import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/**
 * 每日对账任务：每天凌晨 2:00 执行，真实调用对账服务
 */
@Slf4j
@Component
public class DailyReconcileJob {

    /** 对账服务地址 */
    @Value("${water.dispatch.reconcile-url:http://127.0.0.1:8083}")
    private String reconcileServiceUrl;

    /** 内部服务间调用密钥 */
    @Value("${water.internal.secret:water-internal-secret-2026}")
    private String internalSecret;

    @XxlJob("dailyReconcileJobHandler")
    public void execute() {
        XxlJobHelper.log("开始执行每日对账任务, 参数: {}", XxlJobHelper.getJobParam());
        try {
            String url = reconcileServiceUrl + "/reconcile/run";
            org.springframework.web.client.RestTemplate rt = new org.springframework.web.client.RestTemplate();
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Internal-Secret", internalSecret);
            HttpEntity<String> entity = new HttpEntity<>("[]", headers);
            ResponseEntity<String> resp = rt.postForEntity(url, entity, String.class);
            XxlJobHelper.log("对账服务响应: {}", resp.getBody());
            XxlJobHelper.handleSuccess();
        } catch (Exception e) {
            log.error("对账任务执行失败", e);
            XxlJobHelper.handleFail("对账失败: " + e.getMessage());
        }
    }
}
