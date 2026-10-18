package org.openwater.system.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

/**
 * 数据字典（t_sys_dict DDL 列投影，plan §Task 4 New 实体）。
 *
 * <p><b>(dict_type, value) 查重口径</b>（phase1b Task 11 评审要求实体层记录；
 * 查重逻辑由 Task 7/16 的 service 层落实）：DDL 未给该二元组唯一索引
 * （仅普通索引 idx_sys_dict_type），防重靠应用层在新增/修改时按
 * (dict_type, value) 查询拦截，不能依赖数据库兜底。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_sys_dict")
public class SysDict extends MpBaseEntity {

    /**
     * 字典类型码（样例见 V2 种子：enable_status / menu_type）
     */
    private String dictType;

    private String label;

    /**
     * 字典值（varchar；(dict_type,value) 应用层查重，见类 javadoc）
     */
    private String value;

    private Integer sort;

    /**
     * 1=启用 0=停用
     */
    private Integer status;
}
