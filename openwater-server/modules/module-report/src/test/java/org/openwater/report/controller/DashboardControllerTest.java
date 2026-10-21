package org.openwater.report.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.openwater.payment.mapper.IcCardMapper;
import org.openwater.payment.mapper.PaymentOrderMapper;
// 备案（plan ◆ 指令）：块 import 的 org.openwater.security.SecurityContextHolderSetup/Token
// 在盘上不存在（starter-security 无此类）——按 ◆「复制同款内嵌实现，不新建公共类」落文末
// 内嵌静态工具（principal=userId/credentials=username，JwtAuthenticationFilter 装配同款），
// 调用点 login/clear 逐字保留；org.openwater.security.Token 块内未用，同因删除
// （先例 1dc20cc NoticeControllerTest 同款）。
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Duration;
// 备案：trend stub/断言按 ◆「以旧源逻辑体真值为准微调 stub/断言」改 LocalDate.now() 相对值
// （块硬编码 plan 作者当日 2026-10-19：today-6=10-13、stub 日=today 恒末位 index 6，跨日必碎）
// ——旧源窗口 [today-6..today] 语义同块，补 LocalDate import（InspectionControllerTest
// LocalDateTime 补 import 先例同款）。
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 驾驶舱端点直测（120s 短缓存+Redis 异常降级直查+六键/七日/四态/TOP10/当月 nrw）。
 *
 * <p>备案（plan ◆ 指令，块与真值冲突最小修正）：
 * ① SecurityContext 辅助=文末内嵌 SecurityContextHolderSetup（见 import 处备案）。
 * ② stats 块漏 paymentOrderMapper.selectMaps 桩——旧源六键含 paidCount/totalPaidAmount
 * （pay_status=2 聚合，plan 差异表#6），未桩 Mockito 默认空表恒 0、断言 1/28 必碎——按 ◆
 * 微调 stub 补该行（cnt/amt 行键同款），断言/实现零改动。
 * ③ trend 块 stub/断言硬编码 plan 作者当日 2026-10-19——旧源窗口 [today-6..today]（差异表#6
 * 补零口径）跨日必碎——按 ◆ 微调为 LocalDate.now() 相对值（起始日=now-6、stub 日=now 恒
 * index 6），语义同块。
 * ④ recent-bills 旧源语义=实时直查零缓存（差异表#6）——块名 cached…RedisError 下 get 抛错桩/
 * verify set(never) 不经缓存路径平凡成立，直查保真块断言全过，保留。
 */
class DashboardControllerTest {

    private DashboardController controller;
    private MeterReadRecordMapper meterReadRecordMapper;
    private BillMapper billMapper;
    private PaymentOrderMapper paymentOrderMapper;
    private IcCardMapper icCardMapper;
    private StringRedisTemplate stringRedisTemplate;
    private ValueOperations<String, String> valueOperations;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.metering.entity.MeterReadRecord.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.billing.entity.Bill.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.payment.entity.PaymentOrder.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.payment.entity.IcCard.class);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        meterReadRecordMapper = mock(MeterReadRecordMapper.class);
        billMapper = mock(BillMapper.class);
        paymentOrderMapper = mock(PaymentOrderMapper.class);
        icCardMapper = mock(IcCardMapper.class);
        stringRedisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
        ObjectMapper objectMapper = new ObjectMapper();
        controller = new DashboardController(meterReadRecordMapper, billMapper,
                paymentOrderMapper, icCardMapper, stringRedisTemplate, objectMapper);
        SecurityContextHolderSetup.login(7L, "admin");
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void statsSixKeysWithCurrentUserId() {
        when(meterReadRecordMapper.selectCount(any())).thenReturn(5L);
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("cnt", 3L, "amt", new BigDecimal("100")),
                Map.of("cnt", 1L, "amt", new BigDecimal("28"))));
        when(icCardMapper.selectCount(any())).thenReturn(2L);
        when(meterReadRecordMapper.selectCount(any())).thenReturn(5L, 1L);
        // 备案②：块漏 payment 桩——按 ◆ 微调 stub 补（pay_status=2 聚合行，cnt/amt 行键同款）
        when(paymentOrderMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("cnt", 1L, "amt", new BigDecimal("28"))));

        Map<String, Object> data = (Map<String, Object>) controller.stats().getData();

        assertEquals(5L, data.get("meterCount"));
        assertEquals(3L, data.get("billCount"));
        assertEquals(0, new BigDecimal("100").compareTo((BigDecimal) data.get("totalBillAmount")));
        assertEquals(1L, data.get("paidCount"));
        assertEquals(0, new BigDecimal("28").compareTo((BigDecimal) data.get("totalPaidAmount")));
        assertEquals(2L, data.get("icCardCount"));
        assertEquals(1L, data.get("anomalyCount"));
        assertEquals(7L, data.get("currentUserId"));
    }

    @Test
    void cachedFallsBackToDirectQueryOnRedisError() {
        when(valueOperations.get(anyString())).thenThrow(new RuntimeException("redis down"));
        when(billMapper.selectList(any())).thenReturn(List.of(new org.openwater.billing.entity.Bill()));

        var data = controller.recentBills().getData();

        assertEquals(1, ((List<?>) data).size());
        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void trendPadsSevenDays() {
        // 备案③：块硬编码 2026-10-19（作者当日）跨日必碎——按 ◆ 以旧源真值微调为 now 相对值
        //（起始日=now-6 断言 dates[0]；stub 日=now 恒末位 index 6，usage 断言位次不变）
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("d", LocalDate.now().toString(), "v", new BigDecimal("10"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of());

        Map<String, Object> data = (Map<String, Object>) controller.trend().getData();

        List<String> dates = (List<String>) data.get("dates");
        assertEquals(7, dates.size());
        assertEquals(LocalDate.now().minusDays(6).toString(), dates.get(0));
        List<BigDecimal> usage = (List<BigDecimal>) data.get("usage");
        assertEquals(7, usage.size());
        assertEquals(0, new BigDecimal("10").compareTo(usage.get(6)));
        List<BigDecimal> bills = (List<BigDecimal>) data.get("bills");
        assertEquals(0, BigDecimal.ZERO.compareTo(bills.get(0)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void billStatusFillsFourStates() {
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("status", 0, "cnt", 2L, "amt", new BigDecimal("50"))));

        Map<String, Object> data = (Map<String, Object>) controller.billStatus().getData();

        List<Map<String, Object>> items = (List<Map<String, Object>>) data.get("items");
        assertEquals(4, items.size());
        assertEquals("未缴", items.get(0).get("name"));
        assertEquals(2L, items.get(0).get("count"));
        assertEquals("已缴", items.get(1).get("name"));
        assertEquals("逾期", items.get(2).get("name"));
        assertEquals("作废", items.get(3).get("name"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void companyUsageReturnsTopItems() {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("company_code", "HQ001", "v", new BigDecimal("999"))));

        Map<String, Object> data = (Map<String, Object>) controller.companyUsage().getData();

        List<Map<String, Object>> items = (List<Map<String, Object>>) data.get("items");
        assertEquals(1, items.size());
        assertEquals("HQ001", items.get(0).get("companyCode"));
        assertEquals(0, new BigDecimal("999").compareTo((BigDecimal) items.get(0).get("usage")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void nrwComputesMonthlyRate() {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("v", new BigDecimal("100"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("v", new BigDecimal("80"))));

        Map<String, Object> data = (Map<String, Object>) controller.nrw().getData();

        assertEquals(0, new BigDecimal("100").compareTo((BigDecimal) data.get("supplyVolume")));
        assertEquals(0, new BigDecimal("80").compareTo((BigDecimal) data.get("billedVolume")));
        assertEquals(0, new BigDecimal("20").compareTo((BigDecimal) data.get("lossVolume")));
        assertEquals(20.0, (double) data.get("nrwRate"), 1e-9);
    }

    // ==================== cached() 真降级补测（B1-3）：读抛→DB 兜底；写抛→返回值不受影响 ====================
    // 备案：既有 cachedFallsBackToDirectQueryOnRedisError 走 recentBills（实时直查零缓存，
    // 见类注释④）不经 cached() 平凡成立——真降级须挂缓存端点（trend/nrw）取证。

    @Test
    @SuppressWarnings("unchecked")
    void cachedReadFailureOnCachedEndpointStillReturnsDbData() {
        // 缓存读抛（get 抛错）→ 降级直查 loader → DB 数据照常返回，且写缓存仍被尝试
        when(valueOperations.get(anyString())).thenThrow(new RuntimeException("redis down"));
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("d", LocalDate.now().toString(), "v", new BigDecimal("10"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of());

        Map<String, Object> data = (Map<String, Object>) controller.trend().getData();

        List<String> dates = (List<String>) data.get("dates");
        assertEquals(7, dates.size());
        assertEquals(LocalDate.now().minusDays(6).toString(), dates.get(0));
        List<BigDecimal> usage = (List<BigDecimal>) data.get("usage");
        assertEquals(0, new BigDecimal("10").compareTo(usage.get(6)));
        List<BigDecimal> bills = (List<BigDecimal>) data.get("bills");
        assertEquals(0, BigDecimal.ZERO.compareTo(bills.get(0)));
        // 实码 set(key, json, 120L, TimeUnit.SECONDS) —— long/TimeUnit 重载（非 Duration 重载）
        verify(valueOperations).set(anyString(), anyString(), eq(120L), any(TimeUnit.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void cachedWriteFailureDoesNotAffectReturnValue() {
        // 缓存写抛（set 抛错）→ 吞异常降级，loader 结果照常返回
        // 实码重载=（String,String,long,TimeUnit），桩必须对准真调用（Duration 重载桩=假绿陷阱）
        doThrow(new RuntimeException("redis down on write")).when(valueOperations)
                .set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("v", new BigDecimal("100"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("v", new BigDecimal("80"))));

        Map<String, Object> data = (Map<String, Object>) controller.nrw().getData();

        assertEquals(0, new BigDecimal("100").compareTo((BigDecimal) data.get("supplyVolume")));
        assertEquals(0, new BigDecimal("80").compareTo((BigDecimal) data.get("billedVolume")));
        assertEquals(0, new BigDecimal("20").compareTo((BigDecimal) data.get("lossVolume")));
        assertEquals(20.0, (double) data.get("nrwRate"), 1e-9);
    }

    /**
     * SecurityContext 测试桩（备案①内嵌实现——asset MeterInfoServiceImplTest setUp 同款装配）。
     */
    private static final class SecurityContextHolderSetup {

        private SecurityContextHolderSetup() {
        }

        static void login(long userId, String username) {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(userId, username, List.of()));
        }

        static void clear() {
            SecurityContextHolder.clearContext();
        }
    }
}
