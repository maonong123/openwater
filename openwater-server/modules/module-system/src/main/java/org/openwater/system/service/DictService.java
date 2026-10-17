package org.openwater.system.service;

import org.openwater.system.dto.DictSaveRequest;
import org.openwater.system.vo.DictVO;

import java.util.List;

/**
 * 字典管理域（plan §Task 7 端点表 /api/system/dict/*）。
 * (dict_type,value) 应用层查重（R37，Task 13 口径兑现）。
 */
public interface DictService {

    /** GET /dict/by-type/{type} —— 启用项，sort 升序。 */
    List<DictVO> listByType(String type);

    /** POST /dict —— 新增（(dictType,value) 查重，任务 13 口径）。 */
    void create(DictSaveRequest req);

    /** PUT /dict —— 修改（查重除自身）。 */
    void update(DictSaveRequest req);

    /** DELETE /dict/{id} —— 逻辑删除。 */
    void delete(Long id);
}
