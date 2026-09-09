# 水务数据资源整合平台 - 前端（water-web）

基于 **Vue 3 + TypeScript + Vite + Element Plus + Axios + Vue Router + Pinia** 的 B 端管理前端。

## 一、技术栈

| 分类 | 技术 |
| --- | --- |
| 框架 | Vue 3.x（Composition API + `<script setup>`） |
| 语言 | TypeScript |
| 构建 | Vite 5 |
| UI | Element Plus 2.x |
| 状态管理 | Pinia |
| 路由 | Vue Router 4 |
| HTTP | Axios |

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
    ├── types/index.ts      # 公共类型定义
    ├── api/                # 各业务 API 封装
    │   ├── request.ts      # Axios 实例 + 统一拦截器
    │   ├── company.ts
    │   ├── dataAccess.ts
    │   ├── fieldMapping.ts
    │   ├── lineage.ts
    │   ├── meter.ts
    │   ├── billing.ts
    │   ├── payment.ts
    │   ├── iccard.ts
    │   └── reconcile.ts
    ├── router/index.ts     # 路由 + 布局挂载
    ├── layouts/MainLayout.vue  # 侧边栏 + 顶栏主布局
    └── views/              # 业务页面
        ├── company/        #   供水公司管理
        ├── dataAccess/     #   数据接入（接入监控/字段映射配置/数据血缘 三 Tab）
        ├── meter/          #   抄表管理
        ├── billing/        #   账单管理
        ├── payment/        #   支付管理
        ├── iccard/         #   IC卡管理
        └── reconcile/      #   对账管理
```

## 三、接口对接约定

前端通过 Vite 代理把所有 `/api` 请求转发到后端网关 `http://127.0.0.1:8080`。
网关通过 Nacos 服务发现以 `lb://` 路由转发，按 `Path=/api/<service>/**` 匹配，通常 `StripPrefix=2` 后到达各业务服务（控制器自带服务名前缀）。所有 `/api` 请求需通过网关 JWT/内部密钥校验；浏览器仅携带 Bearer，内部服务间 Feign 调用携带 `X-Internal-Secret`。

| 前端路径 | 网关路由 | 后端服务 |
| --- | --- | --- |
| `/api/data-center/company/**` | water-data-center | 供水公司 |
| `/api/data-center/data-access/**` | water-data-center | 数据接入（http-json/csv 上报、质量监控） |
| `/api/data-center/field-mapping/**` | water-data-center | 字段映射配置 |
| `/api/data-center/data-lineage` | water-data-center | 数据血缘查询 |
| `/api/meter/meter/**` | water-service-meter | 抄表 |
| `/api/billing/billing/**` | water-service-billing | 账单 |
| `/api/payment/payment/**` | water-service-payment | 支付 |
| `/api/iccard/iccard/**` | water-service-iccard | IC卡 |
| `/api/reconcile/reconcile/**` | water-service-reconcile | 对账 |

## 四、启动

```bash
# 1. 安装依赖
npm install

# 2. 开发模式（默认 http://localhost:5173）
npm run dev
```

> 启动前请先确保 Nacos、MySQL、Kafka、Redis 已启动，再启动各后端服务并确认已注册到 Nacos，最后通过网关 8080 访问。

## 五、构建

```bash
npm run build      # 类型检查 + 打包到 dist/
npm run preview    # 预览打包产物
```
