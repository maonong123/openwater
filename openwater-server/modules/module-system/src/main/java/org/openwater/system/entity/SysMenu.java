package org.openwater.system.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;
import org.openwater.system.entity.enums.MenuType;

/**
 * 菜单：动态路由 + 按钮权限（t_sys_menu DDL 列投影，plan §Task 4 New 实体）。
 *
 * <p><b>visible 与 status 双开关语义</b>（phase1b Task 11 评审要求在实体层记录；
 * 实现分工的正式成文在 Task 16 service 层）：
 * <ul>
 *   <li><b>visible（路由可见性，默认 1）</b>：控制菜单是否进入前端导航/路由表，
 *       服务「隐藏但可直达」的场景；按钮（BUTTON）无路由意义，其控制以 perm 为准。</li>
 *   <li><b>status（业务启停，默认 1）</b>：下线一个菜单/按钮位；后端按 perm 鉴权时，
 *       status=0 应直接拒绝，而不只是前端不渲染。</li>
 *   <li><b>组合口径</b>：visible=1 且 status=0 → 前端可见、后端禁用（防止只删前端渲染的
 *       半下线态）；两者任一为 0 都剥夺可操作性。分工原则：visible 管渲染，status 管鉴权。</li>
 * </ul>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_sys_menu")
public class SysMenu extends MpBaseEntity {

    /**
     * 父菜单 id（根为 0；idx_sys_menu_parent）
     */
    private Long parentId;

    private String name;

    /**
     * 前端路由，按钮为空
     */
    private String path;

    /**
     * 组件路径，目录/按钮为空
     */
    private String component;

    private String icon;

    private Integer sort;

    /**
     * 1目录 2菜单 3按钮（MenuType 经 @EnumValue 直落 TINYINT）
     */
    private MenuType menuType;

    /**
     * 权限码，如 system:user:create（按钮的鉴权载体，status 的作用对象）
     */
    private String perm;

    /**
     * 路由可见性（双开关语义见类 javadoc）
     */
    private Integer visible;

    /**
     * 业务启停（双开关语义见类 javadoc）
     */
    private Integer status;
}
