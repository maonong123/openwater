package org.openwater.system.vo;

/**
 * 字典出口 VO（GET /dict/by-type/{type} 返回启用项，status 一并出便于前端判别）。
 */
public record DictVO(Long id, String dictType, String label, String value,
                     Integer sort, Integer status) {
}
