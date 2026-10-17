package org.openwater.system.service;

import org.openwater.common.result.PageResult;
import org.openwater.system.dto.UserSaveRequest;
import org.openwater.system.dto.UserUpdateRequest;
import org.openwater.system.vo.UserVO;

/**
 * 用户管理域（plan §Task 7 端点表 /api/system/user/*）。
 *
 * @param currentUserId 当前登录用户 id（controller 自 SecurityContext 取，AuthController
 *                      同款读法；服务层不依赖静态上下文以便纯 Mockito 测试）
 */
public interface UserService {

    /** GET /user/page —— username 模糊过滤，create_time 倒序（旧 port 口径）。 */
    PageResult<UserVO> page(long current, long size, String username);

    /** POST /user —— 新增（必填 username/password/nickname/deptId，用户名查重）。 */
    void create(UserSaveRequest req);

    /**
     * PUT /user —— 修改（partial patch，null=保持；username 改动走查重，除自身）。
     * 停用自己拒绝（旧 changeStatus「不能停用自己」语义平移，申报点）。
     */
    void update(UserUpdateRequest req, Long currentUserId);

    /** DELETE /user/{id} —— 逻辑删除；删除自己拒绝；user_role 关联行保留（R36 申报）。 */
    void delete(Long id, Long currentUserId);

    /** PUT /user/{id}/password —— 管理员重置（newPassword ≥6 位，BCrypt 编码写库）。 */
    void resetPassword(Long id, String newPassword);
}
