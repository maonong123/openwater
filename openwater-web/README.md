# 水务数据资源整合平台 - 前端（water-web）

基于 **Vue 3 + TypeScript + Vite + Element Plus + Axios + Vue Router + Pinia + ECharts** 的 B 端管理前端。

## 一、技术栈

| 分类 | 技术 |
| --- | --- |
| 框架 | Vue 3.x（Composition API + `<script setup>`） |
| 语言 | TypeScript |
| 构建 | Vite 5（echarts / element-plus / vue-vendor 手动分包） |
| UI | Element Plus 2.x |
| 状态管理 | Pinia |
| 路由 | Vue Router 4 |
| HTTP | Axios |
| 图表 | ECharts 6 |

## 二、目录结构

```
water-web
├── index.html
├── package.json
├── vite.config.ts          # 开发代理 /api -> http://127.0.0.1:8080 (网关)
├── tsconfig.json
├── .env.development
└── src
    ├── main.ts             # 入口（挂载 ElementPlus + 中文语言包）
    ├── App.vue
    ├── env.d.ts
    ├── styles/index.css    # 全局设计系统（主色/侧边栏/卡片/表格规范）
    ├── auth.ts             # Token 与用户信息本地存取
    ├── types/index.ts      # 公共类型定义
    ├── utils/              # format.ts(时间/金额) / download.ts(Excel 下载) 等
    ├── api/                # 各业务 API 封装（Axios 统一拦截器）
    │   ├── request.ts      # Axios 实例 + Bearer Token + 401 跳登录
    │   ├── login.ts / user.ts / operators.ts        # 登录/用户/人员下拉
    │   ├── company.ts / customer.ts                 # 供水公司/客户档案
    │   ├── dataAccess.ts / fieldMapping.ts / lineage.ts  # 数据接入/字段映射/血缘
    │   ├── meter.ts / meterinfo.ts                  # 抄表/表务
    │   ├── billing.ts / payment.ts / iccard.ts / price.ts  # 账单/支付/IC卡/水价
    │   ├── reconcile.ts / urge.ts                   # 对账/催缴
    │   ├── alarm.ts / workorder.ts / inspection.ts  # 报警/工单/巡检
    │   ├── dashboard.ts / report.ts / notice.ts     # 看板/报表/通知
    │   └── ...（共 22 个业务模块）
    ├── router/index.ts     # 路由 + 登录守卫 + 页面级角色控制(meta.roles)
    ├── layouts/MainLayout.vue  # 侧边栏(分组+折叠) + 顶栏(面包屑/通知铃铛/头像)
    └── views/              # 23 个业务页面（见下表）
```

## 三、页面清单（/src/views）

### 独立路由
| 页面 | 路径 | 说明 |
| --- | --- | --- |
| login | `/login` | 登录页（水元素动效，未登录自动跳转） |
| bigscreen | `/bigscreen` | 可视化数据大屏（1920×1080 自适应，60s 刷新） |

### 总览组
| 页面 | 路径 | 说明 |
| --- | --- | --- |
| dashboard | `/dashboard` | 首页看板（KPI 卡 + ECharts 趋势/分布/NRW 产销差） |
| workbench | `/workbench` | 工作台（待办中心/快捷入口/公告/最近工单/服务健康摘要） |
| alarm | `/alarm` | 报警中心（四类报警/分级/处理闭环/时效分析/转工单） |
| report | `/report` | 报表中心（月度报表 Excel 导出/DMA 分区水量平衡/工单统计） |

### 业务管理组
| 页面 | 路径 | 说明 |
| --- | --- | --- |
| company | `/company` | 供水公司管理（1/2/3 级公司档案） |
| customer | `/customer` | 客户档案（客户 360 视图/变更审批流：过户/销户） |
| dataAccess | `/data-access` | 数据接入（上报/质量监控/字段映射/数据血缘） |
| meter | `/meter` | 抄表管理（Excel 导入导出/异常读数处置） |
| meterinfo | `/meterinfo` | 表务管理（水表档案全生命周期/换表/故障率统计） |
| workorder | `/workorder` | 维修工单（报警联动派单/时效趋势） |
| inspection | `/inspection` | 巡检管理（异常上报自动转工单） |
| billing | `/billing` | 账单管理（阶梯水价出账/逾期标记） |
| urge | `/urge` | 欠费催缴（违约金计算/催缴单导出） |
| payment | `/payment` | 支付管理（支付↔账单核销联动） |
| iccard | `/iccard` | IC 卡管理（开卡/充值/扣费/资金流水） |
| price | `/price` | 水价管理（阶梯档位 CRUD + 区间重叠校验） |
| reconcile | `/reconcile` | 对账管理（自动对账/差异处理） |

### 系统管理组
| 页面 | 路径 | 说明 |
| --- | --- | --- |
| user | `/user` | 用户管理（仅 admin，重置密码/启停用） |
| log | `/log` | 操作日志（@SysLog 审计，Excel 导出） |
| system | `/system` | 系统监控（8 服务+MySQL/Redis/Kafka 健康探测，15s 刷新） |
| profile | `/profile` | 个人信息（修改资料/修改密码） |

## 四、接口对接约定

前端通过 Vite 代理把所有 `/api` 请求转发到后端网关 `http://127.0.0.1:8080`。
网关按 **`/api/<模块>/<模块>/方法` 双前缀约定**（`StripPrefix=2`）路由到各服务；所有 `/api` 请求需通过网关 JWT/内部密钥校验：浏览器携带 `Authorization: Bearer <JWT>`，服务间 Feign 调用携带 `X-Internal-Secret`（不下发浏览器）。

| 前端路径 | 网关路由 → 后端服务 | 功能 |
| --- | --- | --- |
| `/api/data-center/**` | water-data-center | 供水公司/数据接入/字段映射/血缘 |
| `/api/dashboard/**` | water-data-center | 首页看板统计 |
| `/api/alarm/**` | water-data-center | 统一报警中心 |
| `/api/report/**` | water-data-center | 统计报表/DMA 水量平衡 |
| `/api/customer/**` | water-data-center | 客户档案/变更审批 |
| `/api/urge/**` | water-data-center | 欠费催缴 |
| `/api/meterinfo/**` | water-data-center | 表务管理 |
| `/api/notice/**` | water-data-center | 通知公告 |
| `/api/workorder/**` | water-data-center | 维修工单 |
| `/api/inspection/**` | water-data-center | 巡检管理 |
| `/api/system/**` | water-data-center | 系统健康监控 |
| `/api/log/**` | water-data-center | 操作日志 |
| `/api/job/**` | water-data-center | 定时任务手动触发 |
| `/api/meter/**` | water-service-meter | 抄表 |
| `/api/reconcile/**` | water-service-reconcile | 对账 |
| `/api/payment/**` | water-service-payment | 支付 |
| `/api/iccard/**` | water-service-iccard | IC 卡 |
| `/api/billing/**` | water-service-billing | 账单 |
| `/api/user/**` | water-service-user | 登录/用户/鉴权 |

## 五、启动

```bash
# 1. 安装依赖
npm install

# 2. 开发模式（默认 http://localhost:5173）
npm run dev
```

> 启动前请先确保 Nacos、MySQL、Kafka、Redis 已启动，再启动各后端服务并确认已注册到 Nacos，最后通过网关 8080 访问。
> 默认账号：`admin/admin123`（超管）、`operator/123456`（操作员）。

## 六、构建

```bash
npm run build      # 类型检查 + 打包到 dist/
npm run preview    # 预览打包产物
```
