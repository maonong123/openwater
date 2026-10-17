package org.openwater.system.service;

import org.openwater.common.result.PageResult;
import org.openwater.system.entity.SysLoginLog;
import org.openwater.system.entity.SysOperLog;

/**
 * 日志查询域（plan §Task 7 端点表：GET /log/oper-page、GET /log/login-page；
 * 追加型日志表直接以实体出（port 自旧 LogController 的 Page&lt;SysLog&gt; 直出惯例，
 * 两表无敏感列），分页统一 PageResult 出口（R28））。
 */
public interface LogQueryService {

    /**
     * GET /oper-page —— sys_oper_log 分页（module/username/success 过滤，create_time 倒序）。
     */
    PageResult<SysOperLog> operPage(long current, long size, String module, String username, Integer success);

    /**
     * GET /login-page —— sys_login_log 分页（username/success 过滤，create_time 倒序）。
     */
    PageResult<SysLoginLog> loginPage(long current, long size, String username, Integer success);
}
