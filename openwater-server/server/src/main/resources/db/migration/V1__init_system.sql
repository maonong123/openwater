-- OpenWater system schema (RBAC) — BaseEntity 基列: id BIGINT PK, create_time, update_time, deleted, version
CREATE TABLE t_sys_dept (
  id          BIGINT       NOT NULL COMMENT '雪花ID' PRIMARY KEY,
  parent_id   BIGINT       NOT NULL DEFAULT 0,
  name        VARCHAR(64)  NOT NULL,
  sort        INT          NOT NULL DEFAULT 0,
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP,
  deleted     TINYINT      NOT NULL DEFAULT 0,
  version     INT          NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门';

CREATE TABLE t_sys_user (
  id              BIGINT       NOT NULL PRIMARY KEY,
  dept_id         BIGINT       NOT NULL COMMENT '挂部门（单组织+部门模型）',
  username        VARCHAR(64)  NOT NULL,
  password        VARCHAR(100) NOT NULL COMMENT 'BCrypt',
  nickname        VARCHAR(64)  NOT NULL,
  mobile          VARCHAR(20)  NULL,
  email           VARCHAR(128) NULL,
  status          TINYINT      NOT NULL DEFAULT 1,
  last_login_time DATETIME     NULL,
  create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time     DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP,
  deleted         TINYINT      NOT NULL DEFAULT 0,
  version         INT          NOT NULL DEFAULT 0,
  UNIQUE KEY uk_sys_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户';

CREATE TABLE t_sys_role (
  id          BIGINT      NOT NULL PRIMARY KEY,
  name        VARCHAR(64) NOT NULL,
  code        VARCHAR(64) NOT NULL,
  remark      VARCHAR(255) NULL,
  sort        INT         NOT NULL DEFAULT 0,
  status      TINYINT     NOT NULL DEFAULT 1,
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME    NULL ON UPDATE CURRENT_TIMESTAMP,
  deleted     TINYINT     NOT NULL DEFAULT 0,
  version     INT         NOT NULL DEFAULT 0,
  UNIQUE KEY uk_sys_role_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色';

CREATE TABLE t_sys_menu (
  id          BIGINT       NOT NULL PRIMARY KEY,
  parent_id   BIGINT       NOT NULL DEFAULT 0,
  name        VARCHAR(64)  NOT NULL,
  path        VARCHAR(128) NULL COMMENT '前端路由,按钮为空',
  component   VARCHAR(128) NULL COMMENT '组件路径,目录/按钮为空',
  icon        VARCHAR(64)  NULL,
  sort        INT          NOT NULL DEFAULT 0,
  menu_type   TINYINT      NOT NULL COMMENT '1目录 2菜单 3按钮',
  perm        VARCHAR(128) NULL COMMENT '权限码,如 system:user:create',
  visible     TINYINT      NOT NULL DEFAULT 1,
  status      TINYINT      NOT NULL DEFAULT 1,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP,
  deleted     TINYINT      NOT NULL DEFAULT 0,
  version     INT          NOT NULL DEFAULT 0,
  KEY idx_sys_menu_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜单(动态路由+按钮权限)';

CREATE TABLE t_sys_user_role (
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (user_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户角色';

CREATE TABLE t_sys_role_menu (
  role_id BIGINT NOT NULL,
  menu_id BIGINT NOT NULL,
  PRIMARY KEY (role_id, menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色菜单';

CREATE TABLE t_sys_dict (
  id          BIGINT      NOT NULL PRIMARY KEY,
  dict_type   VARCHAR(64) NOT NULL,
  label       VARCHAR(64) NOT NULL,
  value       VARCHAR(64) NOT NULL,
  sort        INT         NOT NULL DEFAULT 0,
  status      TINYINT     NOT NULL DEFAULT 1,
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME    NULL ON UPDATE CURRENT_TIMESTAMP,
  deleted     TINYINT     NOT NULL DEFAULT 0,
  version     INT         NOT NULL DEFAULT 0,
  KEY idx_sys_dict_type (dict_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据字典';

CREATE TABLE t_sys_login_log (
  id          BIGINT       NOT NULL PRIMARY KEY,
  user_id     BIGINT       NULL,
  username    VARCHAR(64)  NOT NULL,
  ip          VARCHAR(64)  NULL,
  success     TINYINT      NOT NULL,
  message     VARCHAR(255) NULL,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='登录日志(追加型无逻辑删除)';

CREATE TABLE t_sys_oper_log (
  id          BIGINT       NOT NULL PRIMARY KEY,
  user_id     BIGINT       NULL,
  username    VARCHAR(64)  NULL,
  module      VARCHAR(64)  NOT NULL,
  action      VARCHAR(64)  NOT NULL,
  target      VARCHAR(255) NULL COMMENT 'resource id or param summary',
  ip          VARCHAR(64)  NULL,
  cost_ms     INT          NOT NULL DEFAULT 0,
  success     TINYINT      NOT NULL DEFAULT 1,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志(追加型无逻辑删除)';
