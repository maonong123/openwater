package org.openwater.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.system.dto.MenuSaveRequest;
import org.openwater.system.entity.SysMenu;
import org.openwater.system.mapper.SysMenuMapper;
import org.openwater.system.service.MenuService;
import org.openwater.system.tree.TreeBuilder;
import org.openwater.system.vo.AdminMenuTreeVO;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 菜单管理实现（旧 port 无菜单管理面，plan §Task 7 new-open；环拒绝=R33 兑现
 * Task 15 M3）。管理树=R31：数据源全表查询（BaseMapper.selectList 自动 @TableLogic
 * 剔软删），<b>含 BUTTON 与隐藏/停用行</b>（管理面须可编辑启停；类型过滤仅期限于
 * 前端路由树——PermsLoader.routeTreeOf），内存构树 root=0、兄弟 sort 全局序、
 * 断链/自指兜底为根（TreeBuilder）；<b>环拒绝不发生在构建期</b>（R33：职责在本域
 * CRUD 校验期）。
 *
 * <p>R33（报）：create/update 均沿链上溯检查——parent 软删（selectById 为 null，
 * @TableLogic）或停用（status=0）→ 默拒；update 场景 parentId==自身 或祖先链回到
 * 自身 → 拒（ResultCode.VALIDATE_FAILED 400 申报）。parentId 缺省 0（根）；
 * update 未提交 parentId 视为不改动（不校验父级）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MenuServiceImpl implements MenuService {

    private static final Long ROOT = 0L;

    private final SysMenuMapper menuMapper;

    @Override
    public List<AdminMenuTreeVO> adminTree() {
        List<SysMenu> menus = menuMapper.selectList(
                Wrappers.<SysMenu>lambdaQuery().orderByAsc(SysMenu::getSort));
        List<SysMenu> sorted = menus.stream()
                .sorted(Comparator.comparing(SysMenu::getSort, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        List<AdminMenuTreeVO> nodes = new ArrayList<>(sorted.size());
        for (SysMenu menu : sorted) {
            nodes.add(toVo(menu));
        }
        return TreeBuilder.build(nodes, AdminMenuTreeVO::id, AdminMenuTreeVO::parentId,
                (parent, child) -> parent.children().add(child));
    }

    private static AdminMenuTreeVO toVo(SysMenu m) {
        return new AdminMenuTreeVO(m.getId(), m.getParentId(), m.getName(), m.getPath(),
                m.getComponent(), m.getIcon(), m.getSort(), m.getMenuType(), m.getPerm(),
                m.getVisible(), m.getStatus(), new ArrayList<>());
    }

    @Override
    public void create(MenuSaveRequest req) {
        if (!StringUtils.hasText(req.name())) throw new BusinessException(ResultCode.VALIDATE_FAILED, "菜单名称不能为空");
        if (req.menuType() == null) throw new BusinessException(ResultCode.VALIDATE_FAILED, "菜单类型不能为空");

        Long parentId = req.parentId() == null ? ROOT : req.parentId();
        if (!ROOT.equals(parentId)) {
            requireAliveParent(parentId);
        }

        SysMenu menu = new SysMenu();
        menu.setParentId(parentId);
        menu.setName(req.name());
        menu.setPath(req.path());
        menu.setComponent(req.component());
        menu.setIcon(req.icon());
        menu.setSort(req.sort() == null ? 0 : req.sort());
        menu.setMenuType(req.menuType()); // 前置判空保证非 null
        menu.setPerm(req.perm());
        menu.setVisible(req.visible() == null ? 1 : req.visible());
        menu.setStatus(req.status() == null ? 1 : req.status());
        menuMapper.insert(menu);
        log.info("新增菜单: {}", menu.getName());
    }

    @Override
    public void update(MenuSaveRequest req) {
        if (req.id() == null) throw new BusinessException(ResultCode.VALIDATE_FAILED, "菜单id不能为空");
        SysMenu menu = menuMapper.selectById(req.id()); // 载入实体（带 version 乐观锁前提）
        if (menu == null) throw new BusinessException(ResultCode.NOT_FOUND, "菜单不存在");

        if (req.parentId() != null) {
            // R33：父==自身 直接拒（申报）
            if (req.id().equals(req.parentId())) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED, "父级不能是自身");
            }
            // R33：沿父链上溯，回到自身即成环 → 拒（visited 集防既有脏数据的链内环死循环）
            if (!ROOT.equals(req.parentId())) {
                Long cursor = req.parentId();
                Set<Long> visited = new HashSet<>();
                while (cursor != null && !ROOT.equals(cursor)) {
                    if (req.id().equals(cursor)) {
                        throw new BusinessException(ResultCode.VALIDATE_FAILED, "父级链路成环");
                    }
                    if (!visited.add(cursor)) break;
                    SysMenu parent = menuMapper.selectById(cursor);
                    if (parent == null) {
                        throw new BusinessException(ResultCode.VALIDATE_FAILED, "父菜单不存在");
                    }
                    if (parent.getStatus() != null && parent.getStatus() != 1) {
                        throw new BusinessException(ResultCode.VALIDATE_FAILED, "父菜单已停用");
                    }
                    cursor = parent.getParentId();
                }
            }
        }

        if (req.parentId() != null) menu.setParentId(req.parentId());
        if (StringUtils.hasText(req.name())) menu.setName(req.name());
        if (req.path() != null) menu.setPath(req.path());
        if (req.component() != null) menu.setComponent(req.component());
        if (req.icon() != null) menu.setIcon(req.icon());
        if (req.sort() != null) menu.setSort(req.sort());
        if (req.menuType() != null) menu.setMenuType(req.menuType());
        if (req.perm() != null) menu.setPerm(req.perm());
        if (req.visible() != null) menu.setVisible(req.visible());
        if (req.status() != null) menu.setStatus(req.status());
        menuMapper.updateById(menu);
        log.info("修改菜单: id={}", req.id());
    }

    @Override
    public void delete(Long id) {
        SysMenu menu = menuMapper.selectById(id);
        if (menu == null) throw new BusinessException(ResultCode.NOT_FOUND, "菜单不存在");
        menuMapper.deleteById(id); // 逻辑删除：@TableLogic → UPDATE deleted=1
        // 子节点不级联：管理树/路由树构建期按「断链兜底为根」不丢行（申报）
        log.info("删除菜单: id={}", id);
    }

    /** R33 create 面：父必须存在（软删→null→默拒）且启用（停用默拒）。 */
    private void requireAliveParent(Long parentId) {
        SysMenu parent = menuMapper.selectById(parentId);
        if (parent == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "父菜单不存在");
        }
        if (parent.getStatus() != null && parent.getStatus() != 1) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "父菜单已停用");
        }
    }
}
