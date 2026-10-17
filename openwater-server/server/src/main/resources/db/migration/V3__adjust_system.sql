-- V3__adjust_system.sql —— Phase ② Step 0 债务回收（phase1 PROGRESS Task 11 Minor ①/②）
-- 冻结原则：V1/V2 已应用不可编辑，本迁移只做加法调整；迁移头注释即种子/命名约定载体（V2 评审裁定）。

-- 1) Task 11 Minor ①：补 dept_id 维度索引（/user/page 与 dept 过滤数据增量下必须）。
ALTER TABLE t_sys_user ADD INDEX idx_sys_user_dept (dept_id);

-- 2) Task 11 Minor ②：t_sys_menu 双开关列语义成文（与 Task 4 SysMenu javadoc 呼应）。
--    MODIFY 必须携带与 V1 完全一致的 NOT NULL DEFAULT 定义，仅追加 COMMENT。
ALTER TABLE t_sys_menu
    MODIFY COLUMN visible TINYINT NOT NULL DEFAULT 1 COMMENT '是否可见(1=显示 0=隐藏)',
    MODIFY COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用';
