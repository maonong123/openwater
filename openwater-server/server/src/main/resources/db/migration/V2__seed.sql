-- 部门：母组织+3 经营部门
INSERT INTO t_sys_dept (id,parent_id,name,sort) VALUES
 (1001,0,'H2O 演示供水有限公司',0),
 (1101,1001,'营业一所',1),(1102,1001,'营业二所',2),(1103,1001,'客服中心',3);

-- 角色：admin 全量 / operator 增删改 / viewer 只读
INSERT INTO t_sys_role (id,name,code,sort) VALUES
 (2001,'超级管理员','admin',1),(2002,'业务操作员','operator',2),(2003,'只读用户','viewer',3);

-- 菜单（v1 仅系统管理；业务模块菜单由后续阶段 V3+ 追加）
INSERT INTO t_sys_menu (id,parent_id,name,path,component,icon,sort,menu_type,perm) VALUES
 (3000,0,'系统管理','/system',NULL,'setting',10,1,NULL),
 (3100,3000,'用户管理','/system/user','system/user/index','user',1,2,'system:user:list'),
 (3111,3100,'用户新增',NULL,NULL,NULL,1,3,'system:user:create'),
 (3112,3100,'用户编辑',NULL,NULL,NULL,2,3,'system:user:update'),
 (3113,3100,'用户删除',NULL,NULL,NULL,3,3,'system:user:delete'),
 (3114,3100,'重置密码',NULL,NULL,NULL,4,3,'system:user:resetPassword'),
 (3200,3000,'角色管理','/system/role','system/role/index','star',2,2,'system:role:list'),
 (3211,3200,'角色新增',NULL,NULL,NULL,1,3,'system:role:create'),
 (3212,3200,'角色编辑',NULL,NULL,NULL,2,3,'system:role:update'),
 (3213,3200,'角色删除',NULL,NULL,NULL,3,3,'system:role:delete'),
 (3300,3000,'菜单管理','/system/menu','system/menu/index','menu',3,2,'system:menu:list'),
 (3311,3300,'菜单新增',NULL,NULL,NULL,1,3,'system:menu:create'),
 (3312,3300,'菜单编辑',NULL,NULL,NULL,2,3,'system:menu:update'),
 (3313,3300,'菜单删除',NULL,NULL,NULL,3,3,'system:menu:delete'),
 (3400,3000,'部门管理','/system/dept','system/dept/index','tree',4,2,'system:dept:list'),
 (3411,3400,'部门新增',NULL,NULL,NULL,1,3,'system:dept:create'),
 (3412,3400,'部门编辑',NULL,NULL,NULL,2,3,'system:dept:update'),
 (3413,3400,'部门删除',NULL,NULL,NULL,3,3,'system:dept:delete'),
 (3500,3000,'字典管理','/system/dict','system/dict/index','book',5,2,'system:dict:list'),
 (3511,3500,'字典新增',NULL,NULL,NULL,1,3,'system:dict:create'),
 (3512,3500,'字典编辑',NULL,NULL,NULL,2,3,'system:dict:update'),
 (3513,3500,'字典删除',NULL,NULL,NULL,3,3,'system:dict:delete'),
 (3600,3000,'日志审计','/system/log','system/log/index','document',6,2,'system:log:list');

-- admin=全部菜单；operator=除删除按钮；viewer=仅菜单无按钮
INSERT INTO t_sys_role_menu (role_id,menu_id)
SELECT 2001,id FROM t_sys_menu;
INSERT INTO t_sys_role_menu (role_id,menu_id)
SELECT 2002,id FROM t_sys_menu WHERE perm IS NULL OR (perm NOT LIKE '%:delete');
INSERT INTO t_sys_role_menu (role_id,menu_id)
SELECT 2003,id FROM t_sys_menu WHERE menu_type<>3;

-- 字典样例
INSERT INTO t_sys_dict (id,dict_type,label,value,sort) VALUES
 (4001,'enable_status','启用','1',1),(4002,'enable_status','停用','0',2),
 (4003,'menu_type','目录','1',1),(4004,'menu_type','菜单','2',2),(4005,'menu_type','按钮','3',3);

-- 账号（密码哈希由 PasswordHashPrinter 现场生成后固化，勿手改；admin/admin123, operator/123456）
INSERT INTO t_sys_user (id,dept_id,username,password,nickname) VALUES
 (5001,1001,'admin','$2a$10$XcR.CPKvuMqua.DgCzROke0LTd8mJeC4xmtytfzyyeb0yI3Jblaf6','系统管理员'),
 (5002,1101,'operator','$2a$10$9eksTaGHnKXTvsABKThFMeUWu5yzqtNhHJxTj/1vidR0bTK.bAgIS','张操作员');
INSERT INTO t_sys_user_role VALUES (5001,2001),(5002,2002);
