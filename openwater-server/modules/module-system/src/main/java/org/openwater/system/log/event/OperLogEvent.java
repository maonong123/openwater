package org.openwater.system.log.event;

/**
 * 操作日志事件（OperLogAspect 发布 → OperLogListener 返回）。
 *
 * <p>字段为控制者裁定 R34 清单（module/action/target/username/ip/costMs/success）
 * 的落库适用集，两处偏差申报：
 * <ul>
 *   <li>增加 userId：t_sys_oper_log 有 user_id 列（「操作用户 id（匿名操作允许 NULL）」），
 *       切面从 SecurityContext 拿 Long principal 成本为零，无理由不留痕；</li>
 *   <li>不携带 message：旧 SysLogAspect 的 errorMsg/入参 JSON 通道在 t_sys_oper_log
 *       DDL 中无对应列（V1 只有 module/action/target/ip/cost_ms/success），无处落库，
 *       也不引入旧 port 的任意对象 JSON 序列化/脱敏复杂度。</li>
 * </ul>
 *
 * <p>发布通道 semantics：starter-mq 默认 SpringEventPublisher → 同一线程，
 * listener @EventListener 同步消费，insert 在业务响应返回前完成（Phase 1 正确口径）。
 *
 * @param module  操作模块（注解字面量）
 * @param action  操作动作（注解字面量）
 * @param target  操作对象：注解字面量优先，为空时取方法入参首个 Long 的字符串（可 null）
 * @param userId  操作用户 id（匿名场景允许 null，DDL 同口径）
 * @param username 操作用户名（匿名场景为字符串"系统"/ null 哨兵见切面）
 * @param ip      客户端 IP（request.getRemoteAddr() 直连口径，Phase 1 不解析 XFF）
 * @param costMs  端点耗时毫秒（System.currentTimeMillis 差值，旧 port 同款计时器）
 * @param success 1=成功 0=失败（旧 port 语义：业务异常亦计失败）
 */
public record OperLogEvent(String module, String action, String target,
                           Long userId, String username, String ip,
                           int costMs, int success) {
}
