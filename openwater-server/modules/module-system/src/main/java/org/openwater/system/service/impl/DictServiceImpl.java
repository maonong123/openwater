package org.openwater.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.system.dto.DictSaveRequest;
import org.openwater.system.entity.SysDict;
import org.openwater.system.mapper.SysDictMapper;
import org.openwater.system.service.DictService;
import org.openwater.system.vo.DictVO;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 字典管理实现（旧 port 无字典模块，plan §Task 7 new-open）。
 *
 * <p>R37（报）：by-type 查询口径——旧 port 无源可循，采用「仅启用（status=1）+
 * sort 升序」的渲染服务语义；(dict_type,value) 应用层查重：create 同值存在 → 拒、
 * update 除自身 id 外同值存在 → 拒（ResultCode.DATA_ALREADY_EXISTS 409 申报），
 * Task 13 口径（SysDict javadoc）兑现——DDL 无该二元组唯一索引，只能查 Applications 层
 * 兜底。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DictServiceImpl implements DictService {

    private final SysDictMapper dictMapper;

    @Override
    public List<DictVO> listByType(String type) {
        if (!StringUtils.hasText(type)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "字典类型不能为空");
        }
        return dictMapper.selectList(Wrappers.<SysDict>lambdaQuery()
                        .eq(SysDict::getDictType, type)
                        .eq(SysDict::getStatus, 1)
                        .orderByAsc(SysDict::getSort))
                .stream()
                .map(d -> new DictVO(d.getId(), d.getDictType(), d.getLabel(),
                        d.getValue(), d.getSort(), d.getStatus()))
                .toList();
    }

    @Override
    public void create(DictSaveRequest req) {
        if (!StringUtils.hasText(req.dictType())) throw new BusinessException(ResultCode.VALIDATE_FAILED, "字典类型不能为空");
        if (!StringUtils.hasText(req.label())) throw new BusinessException(ResultCode.VALIDATE_FAILED, "字典标签不能为空");
        if (!StringUtils.hasText(req.value())) throw new BusinessException(ResultCode.VALIDATE_FAILED, "字典值不能为空");
        requireValueFree(req.dictType(), req.value(), null);

        SysDict dict = new SysDict();
        dict.setDictType(req.dictType());
        dict.setLabel(req.label());
        dict.setValue(req.value());
        dict.setSort(req.sort() == null ? 0 : req.sort());
        dict.setStatus(req.status() == null ? 1 : req.status());
        dictMapper.insert(dict);
        log.info("新增字典: {} / {}", dict.getDictType(), dict.getValue());
    }

    @Override
    public void update(DictSaveRequest req) {
        if (req.id() == null) throw new BusinessException(ResultCode.VALIDATE_FAILED, "字典id不能为空");
        SysDict dict = dictMapper.selectById(req.id()); // 载入实体（带 version 乐观锁前提）
        if (dict == null) throw new BusinessException(ResultCode.NOT_FOUND, "字典不存在");

        // 生效二元组为 patch 后形状（null/空串视为缺省取库中现值）再查重，除自身
        String effectiveType = StringUtils.hasText(req.dictType()) ? req.dictType() : dict.getDictType();
        String effectiveValue = StringUtils.hasText(req.value()) ? req.value() : dict.getValue();
        requireValueFree(effectiveType, effectiveValue, req.id());

        // M-3 口径统一（Task 16 ③）：字符串字段空串 = 未提供（与查重同 hasText 口径），
        // 禁空串写入 NOT NULL 列；数值字段 null 判定维持（Jackson 空串进 Integer 本就 400）。
        if (StringUtils.hasText(req.dictType())) dict.setDictType(req.dictType());
        if (StringUtils.hasText(req.label())) dict.setLabel(req.label());
        if (StringUtils.hasText(req.value())) dict.setValue(req.value());
        if (req.sort() != null) dict.setSort(req.sort());
        if (req.status() != null) dict.setStatus(req.status());
        dictMapper.updateById(dict);
        log.info("修改字典: id={}", req.id());
    }

    @Override
    public void delete(Long id) {
        SysDict dict = dictMapper.selectById(id);
        if (dict == null) throw new BusinessException(ResultCode.NOT_FOUND, "字典不存在");
        dictMapper.deleteById(id); // 逻辑删除：@TableLogic → UPDATE deleted=1
        log.info("删除字典: id={}", id);
    }

    private void requireValueFree(String dictType, String value, Long excludeId) {
        long count = dictMapper.selectCount(Wrappers.<SysDict>lambdaQuery()
                .eq(SysDict::getDictType, dictType)
                .eq(SysDict::getValue, value)
                .ne(excludeId != null, SysDict::getId, excludeId));
        if (count > 0) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "该字典类型下已有相同值");
        }
    }
}
