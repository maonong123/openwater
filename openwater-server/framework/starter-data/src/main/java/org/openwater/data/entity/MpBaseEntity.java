package org.openwater.data.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * starter-data 框架层 MP 基类实体（不继承任何类）。
 *
 * <p>为何不放 common：common 的 BaseEntity（phase1a Task 2 冻结决策）是纯 POJO，其 javadoc 明示
 * MyBatis-Plus 注解由业务实体层标注——Java 注解只能标在字段声明处，标在被继承字段上无法生效。
 * 故带注解基类不置 common；phase1b Task 4 起 module-system 自持本地基类（裁定 R1），
 * Phase ② Step 1 D-S1-1 控制者裁定移入本框架层（单源），全仓业务模块 import 共享。
 *
 * <p>与 t_sys_dept / t_sys_user / t_sys_role / t_sys_menu / t_sys_dict 的 5 根基列
 * （id / create_time / update_time / deleted / version，见 db/migration/V1__init_system.sql）对齐：
 * <ul>
 *   <li>{@code @TableId(type = IdType.ASSIGN_ID)}：雪花 ID，叶子实体无需重复标注：</li>
 *   <li>createTime / updateTime 必须带 fill 注解：starter-data 的 MyMetaObjectHandler
 *       只 strictFill 带 fill 注解的字段，漏注解则审计字段填充静默失效
 *       （phase1a Task 6 评审登记口径，plan §Task 4 强制）。</li>
 *   <li>deleted 在 @TableLogic 之外额外带 fill = INSERT：激活 handler 的
 *       strictInsertFill("deleted", 0)，保证插入行实体回填为 0 而非 null。</li>
 *   <li>version 带 @Version：starter-data 的 MybatisPlusConfig 已注册
 *       OptimisticLockerInnerInterceptor，注解生效。</li>
 * </ul>
 *
 * <p>子实体继承本类时须显式 {@code @EqualsAndHashCode(callSuper = true)}（lombok 告警口径）。
 * 不适用本基类的表：t_sys_user_role / t_sys_role_menu（复合主键、无基列 → 平铺纯 POJO）、
 * t_sys_login_log / t_sys_oper_log（追加型，仅 id + 业务列 + create_time → 平铺独立）。
 */
@Data
public class MpBaseEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键（雪花 ID）
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 逻辑删除：0-未删除 1-已删除（对应 DDL 列 deleted TINYINT 默认 0）
     */
    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;

    /**
     * 乐观锁版本号（@Version 生效前提：starter-data 已注册 OptimisticLockerInnerInterceptor）
     */
    @Version
    private Integer version;
}
