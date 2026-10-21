package org.openwater.ops.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.Result;
import org.openwater.common.result.ResultCode;
import org.openwater.ops.entity.Notice;
import org.openwater.ops.mapper.NoticeMapper;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.openwater.web.context.CurrentUser;
import org.springframework.util.StringUtils;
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
 *
 * <p>port 自 water-supply-platform/water-data-center NoticeController（93 行逐字保真），
 * 差异六处见 plan 2026-10-19 Task 6 差异表：换源/权限码三端（latest 挂
 * {@code ops:notice:latest} 读端零挂牌；save/delete 挂 {@code ops:notice:save|delete}
 * +@OperLog save-notice/delete-notice——权限码照 V13 BUTTON 种子三码收敛，
 * plan 散文「manage 码」以此为准备案）/旧 isAdmin()「仅超级管理员可发布/删除公告」
 * 判定整段删除（D-A3 权限码替代先例，dispatcher/StpUtil 旧 Sa-Token 链同因砍除）/
 * 构造注入仅 {@code final NoticeMapper}（isAdmin 砍除后 user 相关依赖无存，
 * spec §6 SysUserMapper 显名链按 plan 差异表#3/#6 砍除备案）/currentUsername 改
 * CurrentUser.usernameOr（SecurityContext credentials+「系统」回退；B1-1 收敛单源，私有方法删除）/
 * 逻辑体逐字（latest clamp 1..20+last LIMIT、save setId(null)+deleted(0)+publisher、
 * delete deleteById 逻辑删除——T10 G2：旧 updateById 实体式更新被 @TableLogic 排除致空转，
 * 修正备案见 delete 方法行内注释）；
 * B1-4 save 新增 title 空白守卫（400「公告标题不能为空」，VALIDATE_FAILED 现行码，不再逐字）。
 */
@Slf4j
@RestController
@RequestMapping("/api/ops/notice")
@RequiredArgsConstructor
public class NoticeController {

    private final NoticeMapper noticeMapper;

    @PreAuthorize("@ss.hasPermi('ops:notice:latest')")
    @GetMapping("/latest")
    public Result<List<Notice>> latest(@RequestParam(name = "limit", defaultValue = "5") int limit) {
        List<Notice> list = noticeMapper.selectList(
                new LambdaQueryWrapper<Notice>()
                        .eq(Notice::getDeleted, 0)
                        .orderByDesc(Notice::getCreateTime)
                        .last("LIMIT " + Math.min(Math.max(limit, 1), 20)));
        return Result.success(list);
    }

    @PreAuthorize("@ss.hasPermi('ops:notice:save')")
    @OperLog(module = "ops", action = "save-notice")
    @PostMapping("/save")
    public Result<Notice> save(@RequestBody Notice notice) {
        // B1-4 title 空白守卫：对齐 LoginServiceImpl 空白守卫口径（400「…不能为空」），
        // 码取现行 ResultCode.VALIDATE_FAILED（400 参数校验失败，未新增枚举）
        if (!StringUtils.hasText(notice.getTitle())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "公告标题不能为空");
        }
        String username = CurrentUser.usernameOr("系统"); // B1-1 收敛 CurrentUser 单源
        notice.setId(null);
        notice.setDeleted(0);
        notice.setPublisher(username);
        noticeMapper.insert(notice);
        return Result.success(notice);
    }

    @PreAuthorize("@ss.hasPermi('ops:notice:delete')")
    @OperLog(module = "ops", action = "delete-notice")
    @PostMapping("/delete/{id}")
    public Result<Boolean> delete(@PathVariable("id") Long id) {
        // T10 G2 修复备案：旧实体式 updateById(new Notice(){id;deleted=1})——MpBaseEntity.deleted
        // 带 @TableLogic，MP 将逻辑字段排除出 SET 子句致 UPDATE 空转（DB deleted 仍 0、latest 仍返回）；
        // deleteById 在 @TableLogic 下即生成 UPDATE ... SET deleted=1 的逻辑删除。
        noticeMapper.deleteById(id);
        return Result.success(true);
    }
}

