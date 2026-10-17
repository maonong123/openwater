package org.openwater.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.openwater.common.result.PageResult;
import org.openwater.system.entity.SysLoginLog;
import org.openwater.system.entity.SysOperLog;
import org.openwater.system.mapper.SysLoginLogMapper;
import org.openwater.system.mapper.SysOperLogMapper;
import org.openwater.system.service.LogQueryService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 日志查询实现（port 自旧 water-data-center LogController.page 的筛选风格：
 * 条件字段 eq + create_time 倒序；追加型日志表无逻辑删除语义，wrapper 不含 deleted）。
 * 分页 outlet 统一 PageResult（R28；旧为 MP Page 直出，申报）。
 */
@Service
@RequiredArgsConstructor
public class LogQueryServiceImpl implements LogQueryService {

    private final SysOperLogMapper operLogMapper;
    private final SysLoginLogMapper loginLogMapper;

    @Override
    public PageResult<SysOperLog> operPage(long current, long size, String module, String username, Integer success) {
        Page<SysOperLog> p = operLogMapper.selectPage(new Page<>(current, size),
                Wrappers.<SysOperLog>lambdaQuery()
                        .eq(StringUtils.hasText(module), SysOperLog::getModule, module)
                        .eq(StringUtils.hasText(username), SysOperLog::getUsername, username)
                        .eq(success != null, SysOperLog::getSuccess, success)
                        .orderByDesc(SysOperLog::getCreateTime));
        return PageResult.of(p.getTotal(), p.getCurrent(), p.getSize(), p.getRecords());
    }

    @Override
    public PageResult<SysLoginLog> loginPage(long current, long size, String username, Integer success) {
        Page<SysLoginLog> p = loginLogMapper.selectPage(new Page<>(current, size),
                Wrappers.<SysLoginLog>lambdaQuery()
                        .eq(StringUtils.hasText(username), SysLoginLog::getUsername, username)
                        .eq(success != null, SysLoginLog::getSuccess, success)
                        .orderByDesc(SysLoginLog::getCreateTime));
        return PageResult.of(p.getTotal(), p.getCurrent(), p.getSize(), p.getRecords());
    }
}
