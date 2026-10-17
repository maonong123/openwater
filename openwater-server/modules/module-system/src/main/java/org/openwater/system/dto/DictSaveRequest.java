package org.openwater.system.dto;

/**
 * 字典保存请求（POST/PUT /api/system/dict 共用；PUT 时 body.id 必填）。
 * dictType/label/value 必填（三列 NOT NULL）；缺省 sort=0、status=1；
 * (dict_type,value) 应用层查重（裁定 R37 / SysDict javadoc Task 13 口径兑现）。
 */
public record DictSaveRequest(Long id, String dictType, String label, String value,
                              Integer sort, Integer status) {
}
