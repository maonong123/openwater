package org.openwater.asset.service;

import java.util.Map;

/**
 * 客户 360 跨域只读段 SPI（D-A2 第二波，方案 A 解耦定案）。
 *
 * <p>契约：实现由 server 启动器提供（org.openwater.server.crossdomain，
 * 可注入 billing/payment mapper），运行期 Spring 回装 CustomerServiceImpl；
 * module-asset 禁止依赖 billing/payment（reactor 环实录：ProjectCycleException，
 * 备案见 module-asset pom description）。</p>
 *
 * <p>实现约定：返回 LinkedHashMap 含 bills/payments/icCards/icTrans 四键
 * （保序即抽屉 tab 序）；各段 LIMIT 10；无数据段=空 List 不缺键；
 * customerNo 空白→四键全空列表；不抛业务异常（段缺失零异常口径，
 * 对齐 profile 既有五段）。返回 null 视为无跨域段（调用方 putAll 前判空防御）。</p>
 */
public interface CustomerCrossDomainReader {

    /**
     * 读取指定客户编号的跨域四段（账单/支付/IC卡/IC卡流水，各 LIMIT 10）。
     *
     * @param customerNo 客户编号（asset 域唯一外泄键，禁止传客户主键跨域）
     * @return 四键 Map（bills/payments/icCards/icTrans），可能为 null
     */
    Map<String, Object> readSections(String customerNo);
}
