package org.openwater.system.entity.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 菜单类型：1=目录(DIR) 2=菜单(MENU) 3=按钮(BUTTON)。
 *
 * <p>对齐 t_sys_menu.menu_type 列注释与 V2__seed.sql 种子数据（字典 menu_type 1/2/3）。
 * 枚举值经 {@code @EnumValue} 直接落 TINYINT：MP 3.5.2+ 对 @EnumValue 枚举
 * （通用枚举）无需额外 typeHandler 配置即可按 value 读写数据库。
 */
public enum MenuType {

    /**
     * 目录（前端路由容器，无直接页面组件；path 非空、component 为空）
     */
    DIR(1),

    /**
     * 菜单（具体页面组件；path 与 component 均非空）
     */
    MENU(2),

    /**
     * 按钮（页面内操作权限点，以 perm 权限码为载体；path/component 均为空）
     */
    BUTTON(3);

    /**
     * 落库值（MP 通用枚举 @EnumValue 读写依据）
     */
    @EnumValue
    private final Integer value;

    MenuType(Integer value) {
        this.value = value;
    }

    public Integer getValue() {
        return value;
    }
}
