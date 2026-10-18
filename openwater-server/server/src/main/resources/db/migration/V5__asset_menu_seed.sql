-- V5__asset_menu_seed.sql —— Phase ② Step 1 资产域菜单/权限树种子（D-A4）
-- 行结构照 V2__seed.sql 菜单 INSERT 列序：(id,parent_id,name,path,component,icon,sort,menu_type,perm)。
-- 20 行 = 4500 资产管理(DIR) + 4510/4520/4530(MENU) + 16 BUTTON(4511~4516 customer:* / 4521~4527 meter:* / 4531~4533 apply:*)；
-- perm 码前缀 asset:，与 spec §5 端点表逐点一致；目录/菜单行 perm=NULL（asset:* 由 BUTTON 行唯一载荷）。
-- 授权：admin(2001) 全授 20 行；operator(2002) 不授（保留 asset:* 403 负检查样本）。

INSERT INTO t_sys_menu (id,parent_id,name,path,component,icon,sort,menu_type,perm) VALUES
 (4500,0,'资产管理','/asset',NULL,'box',20,1,NULL),
 (4510,4500,'客户管理','/asset/customer','asset/customer/index','user',1,2,NULL),
 (4511,4510,'客户查询',NULL,NULL,NULL,1,3,'asset:customer:list'),
 (4512,4510,'客户新增',NULL,NULL,NULL,2,3,'asset:customer:save'),
 (4513,4510,'客户编辑',NULL,NULL,NULL,3,3,'asset:customer:update'),
 (4514,4510,'客户状态',NULL,NULL,NULL,4,3,'asset:customer:status'),
 (4515,4510,'客户删除',NULL,NULL,NULL,5,3,'asset:customer:delete'),
 (4516,4510,'客户档案',NULL,NULL,NULL,6,3,'asset:customer:profile'),
 (4520,4500,'水表管理','/asset/meter','asset/meter/index','monitor',2,2,NULL),
 (4521,4520,'水表查询',NULL,NULL,NULL,1,3,'asset:meter:list'),
 (4522,4520,'水表新增',NULL,NULL,NULL,2,3,'asset:meter:save'),
 (4523,4520,'水表编辑',NULL,NULL,NULL,3,3,'asset:meter:update'),
 (4524,4520,'水表状态',NULL,NULL,NULL,4,3,'asset:meter:status'),
 (4525,4520,'表务换表',NULL,NULL,NULL,5,3,'asset:meter:change'),
 (4526,4520,'表务流水',NULL,NULL,NULL,6,3,'asset:meter:changes'),
 (4527,4520,'表务统计',NULL,NULL,NULL,7,3,'asset:meter:stats'),
 (4530,4500,'表务台账','/asset/meter/changes','asset/meter/changes/index','notebook',3,2,NULL),
 (4531,4530,'申请创建',NULL,NULL,NULL,1,3,'asset:apply:create'),
 (4532,4530,'申请查询',NULL,NULL,NULL,2,3,'asset:apply:page'),
 (4533,4530,'申请审核',NULL,NULL,NULL,3,3,'asset:apply:audit');

-- 角色-菜单：role 2001(admin) × 20 行（显式列举，照 V2 role_menu 载荷样式）；operator(2002)/viewer 零授
INSERT INTO t_sys_role_menu (role_id,menu_id) VALUES
 (2001,4500),(2001,4510),(2001,4511),(2001,4512),(2001,4513),(2001,4514),(2001,4515),(2001,4516),
 (2001,4520),(2001,4521),(2001,4522),(2001,4523),(2001,4524),(2001,4525),(2001,4526),(2001,4527),
 (2001,4530),(2001,4531),(2001,4532),(2001,4533);
