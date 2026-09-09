# 五项能力整链路验证记录

- 验证日期：2026-09-07
- 后端目录：`D:\shuiwu\water-supply-platform`
- 前端目录：`D:\shuiwu\water-web`
- 说明：本记录仅登记本地实际执行结果；未启动依赖基础设施，因此不将端到端联调视为已完成。

## 构建与测试结果

### 后端

执行命令：

```bash
cd D:\shuiwu\water-supply-platform
mvn -o -q clean verify
```

- 退出码：`0`
- Maven 结果：`BUILD SUCCESS`（命令以退出码 0 完成；`-q` 模式未输出完整构建摘要）
- Surefire 汇总：15 个测试，Failures `0`，Errors `0`，Skipped `0`

| 测试类 | Tests run | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| `com.water.supply.security.JwtUtilTest` | 2 | 0 | 0 | 0 |
| `com.water.supply.security.RequireRolesCheckTest` | 4 | 0 | 0 | 0 |
| `com.water.supply.config.AuthGatewayFilterTest` | 7 | 0 | 0 | 0 |
| `com.water.supply.service.BillingServiceImplTest` | 1 | 0 | 0 | 0 |
| `com.water.supply.service.MeterReadServiceImplTest` | 1 | 0 | 0 | 0 |
| **合计** | **15** | **0** | **0** | **0** |

### 前端

执行命令：

```bash
cd D:\shuiwu\water-web
npm run build
```

- 退出码：`0`
- `vue-tsc --noEmit`：通过（无类型错误，随后执行 Vite）
- Vite：通过，`2358 modules transformed`，`built in 10.71s`
- Vite 提示：存在大于 500 kB 的 chunk 体积警告；不影响本次构建退出码。

## 代码与数据库事实核对

### 网关

- `water-gateway/src/main/resources/application.yml` 中显式 `lb://` 路由数：**19**。
- 网关配置使用 Nacos `NACOS_ADDR`（默认 `127.0.0.1:8848`）与 `NACOS_NS`（默认 `public`）。
- JWT 使用 `water.jwt.secret`；服务间 Feign 注入 `X-Internal-Secret`，密钥配置为 `water.internal.secret`。

### `sql/init.sql` 行号与 DDL 摘要

- `t_field_mapping`：`sql/init.sql:60-75`（`CREATE TABLE` 在第 **61** 行）；保存 `protocol`、`data_type`、源/目标字段、转换方式、启用状态与版本。
- `t_data_lineage`：`sql/init.sql:78-95`（`CREATE TABLE` 在第 **79** 行）；保存批次、公司、协议、接入记录、目标实体/业务号、节点、状态及失败原因。
- 抄表唯一索引：`sql/init.sql:120`，`uk_meter_natural(customer_no, meter_no, read_time)`。
- 账单唯一索引：`sql/init.sql:150`，`uk_bill_natural(customer_no, bill_month)`。
- `paymanager`：角色字段注释在 `sql/init.sql:265`；种子数据在 `sql/init.sql:320`，角色为支付管理员。

### 前端新增能力

- 新增 API 文件：
  - `D:\shuiwu\water-web\src\api\fieldMapping.ts`
  - `D:\shuiwu\water-web\src\api\lineage.ts`
- 数据接入页：`D:\shuiwu\water-web\src\views\dataAccess\index.vue`，包含「接入监控」「字段映射配置」「数据血缘」三个 Tab。
- 后端协议适配器实际实现：`http-json`、`csv`；字段映射应用于适配后的数据，血缘记录写入 `t_data_lineage`。

## 本地无法联调、需手工确认

以下项目未在本次构建验证中伪报成功，需在 Nacos、MySQL、Kafka、Redis 及全部服务启动并注册后人工确认：

1. Nacos 服务注册与服务发现是否正常。
2. 网关 JWT 校验、内部密钥校验、401/403 拦截及请求透传。
3. Feign 经 Nacos 的服务分发与 `X-Internal-Secret` 鉴权。
4. paymanager 与 admin 的支付成功回调、退款 RBAC 真机验证；其他角色应被拒绝。
5. `http-json`/`csv` 数据接入从上报、Kafka 消费、适配、字段映射到业务分发的端到端链路。
6. 数据血缘写入及按批次号/公司编码查询。
7. 抄表按 `customerNo + meterNo + readTime`、账单按 `customerNo + billMonth` 重复提交/生成；需在唯一索引实际落库后确认并发重复提交的数据库兜底行为。
8. `sql/init.sql` 在目标 MySQL 实例执行后的新表、唯一索引及 `paymanager` 种子数据落库。
