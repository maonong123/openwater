package org.openwater.system.log.event;

/**
 * 登录结果事件（Task 6 预留扩展点：Phase 1 无监听器，login_log 本体由 LoginServiceImpl.record
 * 直接落库；后续模块——如报警——可订阅本事件做联动）。
 */
public record LoginLogEvent(String username, String ip, boolean success, String message) {
}
