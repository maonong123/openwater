package com.water.supply.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.Notice;
import com.water.supply.entity.SysUser;
import com.water.supply.mapper.NoticeMapper;
import com.water.supply.mapper.SysUserMapper;
import com.water.supply.result.Result;
import com.water.supply.service.UserRoleService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 系统通知公告接口。
 * 发布权限校验从 Sa-Token 会话取当前用户（JWT 验签时已 login），避免信任可伪造的 X-User-Name 头。
 */
@Slf4j
@RestController
@RequestMapping("/notice")
@RequiredArgsConstructor
public class NoticeController {

    private final NoticeMapper noticeMapper;
    private final UserRoleService userRoleService;
    private final SysUserMapper sysUserMapper;

    @Operation(summary = "最近公告/通知")
    @GetMapping("/latest")
    public Result<List<Notice>> latest(@RequestParam(name = "limit", defaultValue = "5") int limit) {
        List<Notice> list = noticeMapper.selectList(
                new LambdaQueryWrapper<Notice>()
                        .eq(Notice::getDeleted, 0)
                        .orderByDesc(Notice::getCreateTime)
                        .last("LIMIT " + Math.min(Math.max(limit, 1), 20)));
        return Result.success(list);
    }

    @SysLog(module = "通知公告", operation = "发布公告")
    @Operation(summary = "发布公告/通知（仅超级管理员）")
    @PostMapping("/save")
    public Result<Notice> save(@RequestBody Notice notice) {
        String username = currentUsername();
        if (!userRoleService.isAdmin(username)) {
            throw new com.water.supply.exception.BusinessException(
                    com.water.supply.result.ResultCode.FORBIDDEN, "仅超级管理员可发布公告");
        }
        notice.setId(null);
        notice.setDeleted(0);
        notice.setPublisher(username);
        noticeMapper.insert(notice);
        return Result.success(notice);
    }

    @SysLog(module = "通知公告", operation = "删除公告")
    @Operation(summary = "删除公告（逻辑删除，仅超级管理员）")
    @PostMapping("/delete/{id}")
    public Result<Boolean> delete(@PathVariable("id") Long id) {
        String username = currentUsername();
        if (!userRoleService.isAdmin(username)) {
            throw new com.water.supply.exception.BusinessException(
                    com.water.supply.result.ResultCode.FORBIDDEN, "仅超级管理员可删除公告");
        }
        Notice update = new Notice();
        update.setId(id);
        update.setDeleted(1);
        noticeMapper.updateById(update);
        return Result.success(true);
    }

    /** 从登录会话解析当前用户名（不可伪造）；未登录返回 null */
    private String currentUsername() {
        try {
            Long userId = StpUtil.getLoginIdAsLong();
            SysUser user = sysUserMapper.selectById(userId);
            return user == null ? null : user.getUsername();
        } catch (Exception e) {
            log.debug("[Notice] 未获取到登录会话: {}", e.getMessage());
            return null;
        }
    }
}
