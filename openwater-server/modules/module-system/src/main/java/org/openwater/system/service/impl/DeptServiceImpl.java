package org.openwater.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.system.dto.DeptSaveRequest;
import org.openwater.system.entity.SysDept;
import org.openwater.system.mapper.SysDeptMapper;
import org.openwater.system.service.DeptService;
import org.openwater.system.tree.TreeBuilder;
import org.openwater.system.vo.DeptTreeVO;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 部门管理实现（旧 port 无部门管理面，plan §Task 7 new-open；树逻辑=R32 同 R31，
 * 无类型过滤；父级软删/停用默拒、自指/成环拒=R33 口径平移）。
 *
 * <p>树口径：全表查询（@TableLogic 自动滤软删）含停用行，root=0、兄弟 sort 全局序、
 * 断链/自指兜底为根（TreeBuilder）；delete 逻辑删除、不级联——子部门构树期兜底为根，
 * 用户的 dept_id 引用不存在外键（V1 无 FK），不随删（申报）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeptServiceImpl implements DeptService {

    private static final Long ROOT = 0L;

    private final SysDeptMapper deptMapper;

    @Override
    public List<DeptTreeVO> tree() {
        List<SysDept> depts = deptMapper.selectList(
                Wrappers.<SysDept>lambdaQuery().orderByAsc(SysDept::getSort));
        List<SysDept> sorted = depts.stream()
                .sorted(Comparator.comparing(SysDept::getSort, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        List<DeptTreeVO> nodes = new ArrayList<>(sorted.size());
        for (SysDept dept : sorted) {
            nodes.add(toVo(dept));
        }
        return TreeBuilder.build(nodes, DeptTreeVO::id, DeptTreeVO::parentId,
                (parent, child) -> parent.children().add(child));
    }

    private static DeptTreeVO toVo(SysDept d) {
        return new DeptTreeVO(d.getId(), d.getParentId(), d.getName(),
                d.getSort(), d.getStatus(), new ArrayList<>());
    }

    @Override
    public void create(DeptSaveRequest req) {
        if (!StringUtils.hasText(req.name())) throw new BusinessException(ResultCode.VALIDATE_FAILED, "部门名称不能为空");

        Long parentId = req.parentId() == null ? ROOT : req.parentId();
        if (!ROOT.equals(parentId)) {
            requireAliveParent(parentId);
        }

        SysDept dept = new SysDept();
        dept.setParentId(parentId);
        dept.setName(req.name());
        dept.setSort(req.sort() == null ? 0 : req.sort());
        dept.setStatus(req.status() == null ? 1 : req.status());
        deptMapper.insert(dept);
        log.info("新增部门: {}", dept.getName());
    }

    @Override
    public void update(DeptSaveRequest req) {
        if (req.id() == null) throw new BusinessException(ResultCode.VALIDATE_FAILED, "部门id不能为空");
        SysDept dept = deptMapper.selectById(req.id()); // 载入实体（带 version 乐观锁前提）
        if (dept == null) throw new BusinessException(ResultCode.NOT_FOUND, "部门不存在");

        if (req.parentId() != null) {
            if (req.id().equals(req.parentId())) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED, "父级不能是自身");
            }
            if (!ROOT.equals(req.parentId())) {
                // 沿父链上溯成环检查（visited 集防既有脏数据的链内环死循环）
                Long cursor = req.parentId();
                Set<Long> visited = new HashSet<>();
                while (cursor != null && !ROOT.equals(cursor)) {
                    if (req.id().equals(cursor)) {
                        throw new BusinessException(ResultCode.VALIDATE_FAILED, "父级链路成环");
                    }
                    if (!visited.add(cursor)) break;
                    SysDept parent = deptMapper.selectById(cursor);
                    if (parent == null) {
                        throw new BusinessException(ResultCode.VALIDATE_FAILED, "父部门不存在");
                    }
                    if (parent.getStatus() != null && parent.getStatus() != 1) {
                        throw new BusinessException(ResultCode.VALIDATE_FAILED, "父部门已停用");
                    }
                    cursor = parent.getParentId();
                }
            }
        }

        if (req.parentId() != null) dept.setParentId(req.parentId());
        if (StringUtils.hasText(req.name())) dept.setName(req.name());
        if (req.sort() != null) dept.setSort(req.sort());
        if (req.status() != null) dept.setStatus(req.status());
        deptMapper.updateById(dept);
        log.info("修改部门: id={}", req.id());
    }

    @Override
    public void delete(Long id) {
        SysDept dept = deptMapper.selectById(id);
        if (dept == null) throw new BusinessException(ResultCode.NOT_FOUND, "部门不存在");
        deptMapper.deleteById(id); // 逻辑删除：@TableLogic → UPDATE deleted=1
        // 子部门构树期兜底为根；user.dept_id 无外键不级联（申报，见类 javadoc）
        log.info("删除部门: id={}", id);
    }

    private void requireAliveParent(Long parentId) {
        SysDept parent = deptMapper.selectById(parentId);
        if (parent == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "父部门不存在");
        }
        if (parent.getStatus() != null && parent.getStatus() != 1) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "父部门已停用");
        }
    }
}
