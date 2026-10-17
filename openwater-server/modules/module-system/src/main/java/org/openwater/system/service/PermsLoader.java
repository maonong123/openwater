package org.openwater.system.service;

import lombok.RequiredArgsConstructor;
import org.openwater.system.entity.SysMenu;
import org.openwater.system.entity.enums.MenuType;
import org.openwater.system.mapper.SysMenuMapper;
import org.openwater.system.mapper.SysRoleMapper;
import org.openwater.system.menu.MenuTreeVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 权限装载器（Task 6）：登录签 token 用角色编码；profile/routes/perms 三端点用权限与路由树。
 *
 * <p>口径见控制者裁定：R13 角色经 {@code SysRoleMapper.selectRoleCodesByUserId} 联表
 * （含 status=1 旧 port 语义）；R19 路由树=menu_type∈{DIR,MENU}，visible 不参与服务端
 * 过滤（status 管后端拒绝、visible 管前端渲染），数据源 selectUserMenus（SQL 已过滤
 * status/deleted），内存构树按 parentId（根=0），兄弟按 sort 升序（sort 是全局序非树内序，
 * Task 14 遗嘱③，故链入前先 sort 排序再挂接保持兄弟全局相对次序）。
 */
@Service
@RequiredArgsConstructor
public class PermsLoader {

    private final SysMenuMapper menuMapper;
    private final SysRoleMapper roleMapper;

    /**
     * 用户关联的角色编码（启用角色，R13）。
     */
    public List<String> roleCodesOf(Long userId) {
        return roleMapper.selectRoleCodesByUserId(userId);
    }

    /**
     * 用户可持权限码（按钮 perm，SQL 已过滤 status/deleted 且剔除 perm IS NULL）。
     */
    public List<String> permsOf(Long userId) {
        return menuMapper.selectUserPerms(userId);
    }

    /**
     * 用户动态路由树（仅目录+菜单两型，根=0，兄弟按 sort 升序）。
     *
     * <p>孤儿/断链防御：parentId 指向树外或自身时回退为根，不丢菜单。
     */
    public List<MenuTreeVO> routeTreeOf(Long userId) {
        List<SysMenu> menus = menuMapper.selectUserMenus(userId).stream()
                .filter(m -> m.getMenuType() == MenuType.DIR || m.getMenuType() == MenuType.MENU)
                .sorted(Comparator.comparing(SysMenu::getSort, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        Map<Long, MenuTreeVO> byId = new LinkedHashMap<>(menus.size());
        for (SysMenu m : menus) {
            byId.put(m.getId(), toVo(m));
        }
        List<MenuTreeVO> roots = new ArrayList<>();
        for (SysMenu m : menus) {
            MenuTreeVO node = byId.get(m.getId());
            MenuTreeVO parent = m.getParentId() == null ? null : byId.get(m.getParentId());
            if (parent == null || parent == node) {
                roots.add(node);
            } else {
                parent.children().add(node);
            }
        }
        return roots;
    }

    private static MenuTreeVO toVo(SysMenu m) {
        return new MenuTreeVO(m.getId(), m.getName(), m.getPath(), m.getComponent(), m.getIcon(),
                new ArrayList<>());
    }
}
