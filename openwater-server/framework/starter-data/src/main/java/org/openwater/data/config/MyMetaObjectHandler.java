package org.openwater.data.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 自动填充 createTime / updateTime / deleted——updateTime 在 update 时无条件覆填（D-S0-2，区别于 strict 仅 null 语义）
 */
@Component
public class MyMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        this.strictInsertFill(metaObject, "createTime", LocalDateTime.class, LocalDateTime.now());
        this.strictInsertFill(metaObject, "updateTime", LocalDateTime.class, LocalDateTime.now());
        this.strictInsertFill(metaObject, "deleted", Integer.class, 0);
    }

    /**
     * Step 0 裁定 D-S0-2：update 路径无条件覆填 updateTime。
     * strictUpdateFill 官方语义为「仅 null 填充」，而业务 update 走「selectById 载实体 → 改字段 →
     * updateById」工作流时 updateTime 已携库中旧值（非 null），strict 永不触发——审计列不前移，
     * 且显式同值写入不触发 DDL ON UPDATE CURRENT_TIMESTAMP（Task 17 三件套④实证）。
     * setFieldValByName 有 hasSetter 守卫，无该属性实体安全跳过。
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        this.setFieldValByName("updateTime", LocalDateTime.now(), metaObject);
    }
}
