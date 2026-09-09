package com.water.supply.controller;

import com.water.supply.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 系统服务健康监控：探测各微服务端口、MySQL、Redis、Kafka 连通性与延迟。
 * 端口探测用 Socket connect（超时 800ms），并行执行避免串行等待。
 */
@Slf4j
@RestController
@RequestMapping("/system")
@RequiredArgsConstructor
public class SystemHealthController {

    private final DataSource dataSource;
    private final RedisConnectionFactory redisConnectionFactory;

    /** 微服务清单（名称 + 端口） */
    private static final String[][] SERVICES = {
            {"网关服务", "127.0.0.1", "8080"},
            {"数据接入中心", "127.0.0.1", "8081"},
            {"抄表服务", "127.0.0.1", "8082"},
            {"对账服务", "127.0.0.1", "8083"},
            {"支付服务", "127.0.0.1", "8084"},
            {"IC卡服务", "127.0.0.1", "8085"},
            {"账单服务", "127.0.0.1", "8086"},
            {"用户服务", "127.0.0.1", "8087"}
    };

    @Operation(summary = "全链路健康探测")
    @GetMapping("/health")
    public Result<Map<String, Object>> health() {
        ExecutorService pool = Executors.newFixedThreadPool(12);
        try {
            List<CompletableFuture<Map<String, Object>>> futures = new ArrayList<>();
            for (String[] svc : SERVICES) {
                futures.add(CompletableFuture.supplyAsync(() -> probeService(svc[0], svc[1], svc[2]), pool));
            }
            futures.add(CompletableFuture.supplyAsync(() -> probeMysql(), pool));
            futures.add(CompletableFuture.supplyAsync(() -> probeRedis(), pool));
            futures.add(CompletableFuture.supplyAsync(() -> probeService("Kafka 消息队列", "127.0.0.1", "9092"), pool));

            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                    .get(3, TimeUnit.SECONDS);
            List<Map<String, Object>> items = new ArrayList<>();
            long down = 0;
            for (CompletableFuture<Map<String, Object>> f : futures) {
                Map<String, Object> item = f.get();
                items.add(item);
                if (!Boolean.TRUE.equals(item.get("up"))) down++;
            }
            items.sort((a, b) -> Integer.compare((int) a.get("sort"), (int) b.get("sort")));

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            result.put("total", items.size());
            result.put("up", items.size() - down);
            result.put("down", down);
            result.put("allUp", down == 0);
            result.put("items", items);
            return Result.success(result);
        } catch (Exception e) {
            log.error("健康探测异常", e);
            Map<String, Object> err = new HashMap<>();
            err.put("error", e.getMessage());
            return Result.success(err);
        } finally {
            pool.shutdown();
        }
    }

    /** 服务端口探测 */
    private Map<String, Object> probeService(String name, String host, String port) {
        long start = System.currentTimeMillis();
        boolean up;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, Integer.parseInt(port)), 800);
            up = true;
        } catch (Exception e) {
            up = false;
        }
        long cost = System.currentTimeMillis() - start;
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("sort", Integer.parseInt(port) - 8070);
        item.put("name", name);
        item.put("address", host + ":" + port);
        item.put("up", up);
        item.put("latency", up ? cost : null);
        item.put("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
        return item;
    }

    /** MySQL：执行 SELECT 1 */
    private Map<String, Object> probeMysql() {
        long start = System.currentTimeMillis();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("sort", 98);
        item.put("name", "MySQL 数据库");
        item.put("address", "127.0.0.1:3306/water_platform");
        boolean up;
        try (Connection conn = dataSource.getConnection();
             var st = conn.createStatement();
             var rs = st.executeQuery("SELECT 1")) {
            up = rs.next();
        } catch (Exception e) {
            up = false;
            log.warn("MySQL 健康探测失败: {}", e.getMessage());
        }
        long cost = System.currentTimeMillis() - start;
        item.put("up", up);
        item.put("latency", up ? cost : null);
        item.put("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
        return item;
    }

    /** Redis：连接层 PING */
    private Map<String, Object> probeRedis() {
        long start = System.currentTimeMillis();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("sort", 99);
        item.put("name", "Redis 缓存");
        item.put("address", "127.0.0.1:6379");
        boolean up;
        try {
            up = "PONG".equalsIgnoreCase(redisConnectionFactory.getConnection().ping());
        } catch (Exception e) {
            up = false;
            log.warn("Redis 健康探测失败: {}", e.getMessage());
        }
        long cost = System.currentTimeMillis() - start;
        item.put("up", up);
        item.put("latency", up ? cost : null);
        item.put("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
        return item;
    }
}
