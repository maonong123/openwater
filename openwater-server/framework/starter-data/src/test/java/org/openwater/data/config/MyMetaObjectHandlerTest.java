package org.openwater.data.config;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Step 0 裁定 D-S0-2 单测：updateFill 无条件覆填 updateTime
 * （strictUpdateFill 官方语义=仅 null 填充，载实体工作流下永不触发——Task 17 smoke 实证缺陷）。
 *
 * <p>strict 系 API 为注解感知（真环境 TableInfo 由 mapper 初始化注册），故 fixture 须带
 * @TableField(fill) 注解并经 TableInfoHelper.initTableInfo 显式注册（MP 官方单测同法）。
 * 控制者修正 D-S0-4：plan §Task 4 初版裸 POJO 触发 strictInsertFill TableInfo NPE，
 * 属 plan 假设缺陷非实现缺陷（dir - 仅 fixture 与 @BeforeAll 为增补，断言与类名逐字保持）。
 */
class MyMetaObjectHandlerTest {

    /** 与 MpBaseEntity 基列同形的最小 POJO（starter-data 不依赖 lombok，手写访问器）。 */
    public static class Row {
        @TableField(fill = FieldFill.INSERT)
        private LocalDateTime createTime;
        @TableField(fill = FieldFill.INSERT_UPDATE)
        private LocalDateTime updateTime;
        @TableField(fill = FieldFill.INSERT)
        private Integer deleted;

        public LocalDateTime getCreateTime() { return createTime; }
        public void setCreateTime(LocalDateTime v) { this.createTime = v; }
        public LocalDateTime getUpdateTime() { return updateTime; }
        public void setUpdateTime(LocalDateTime v) { this.updateTime = v; }
        public Integer getDeleted() { return deleted; }
        public void setDeleted(Integer v) { this.deleted = v; }
    }

    @BeforeAll
    static void registerTableInfo() {
        // strict 系 API 需要 TableInfo（真环境随 mapper 初始化注册；单测显式注册）
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Row.class);
    }

    @Test
    @DisplayName("updateFill: 已携旧值也强制覆填（修复审计列停滞，Task 17 实证）")
    void updateFillOverwritesExistingUpdateTime() {
        Row row = new Row();
        row.setCreateTime(LocalDateTime.of(2020, 1, 1, 0, 0));
        row.setUpdateTime(LocalDateTime.of(2020, 1, 1, 0, 0));

        new MyMetaObjectHandler().updateFill(SystemMetaObject.forObject(row));

        assertNotNull(row.getUpdateTime());
        assertTrue(row.getUpdateTime().isAfter(row.getCreateTime()));
    }

    @Test
    @DisplayName("updateFill: 无 updateTime 属性对象安全跳过（hasSetter 口径，不抛异常）")
    void updateFillSkipsEntitiesWithoutUpdateTime() {
        class NoAudit {
            private String name;
            public String getName() { return name; }
            public void setName(String v) { this.name = v; }
        }
        NoAudit pojo = new NoAudit();

        assertDoesNotThrow(() -> new MyMetaObjectHandler().updateFill(SystemMetaObject.forObject(pojo)));
    }

    @Test
    @DisplayName("insertFill: null 值 strictFill 补 createTime/updateTime/deleted=0（原行为回归）")
    void insertFillFillsNullAuditFields() {
        Row row = new Row();

        new MyMetaObjectHandler().insertFill(SystemMetaObject.forObject(row));

        assertNotNull(row.getCreateTime());
        assertNotNull(row.getUpdateTime());
        assertEquals(0, row.getDeleted());
    }
}
