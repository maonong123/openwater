# OpenWater D-A2 第二波：360 抽屉补段（bills/payments/icCards/icTrans）spec（2026-10-22）

## 1. 范围与授权

- Phase ④ T5 因 billing→asset 依赖环只交付 meterReads 段；本波补齐 profile 剩余四段（bills/payments/icCards/icTrans），使 360 抽屉达十段全量（customer/meters/changes/applies/meterReads/bills/payments/icCards/icTrans——customer 本体+九数据段）。
- **方案 A（SPI 解耦）定案待用户确认**：module-asset 定义只读 SPI 接口，server 启动器写 impl（可注入 billing/payment mapper），Spring 装配回 CustomerServiceImpl。零依赖环、模块边界干净、billing/payment/asset 三 pom 零改动。
- 零迁移（无 V16）、零新端点（profile 仅增返回键）、前端仅扩 360 抽屉四 tab。

## 2. 依赖环真相与方案定案（实码取证，2026-10-22）

- 依赖链实码：payment→billing→asset→metering 单向（三 pom 逐行核验：module-billing L26→metering L29→asset；module-payment L25→billing；module-asset L38→metering）。
- billing→asset 唯一使用点：UrgeController L57 注入 CustomerMapper、L227 批量补客户地址。asset 侧引入 billing/payment 即 Maven ProjectCycleException（Phase ④ Gate 实录）。
- server 启动器依赖全部 7 模块且 scanBasePackages 覆盖 org.openwater.{asset,billing,payment} → **SPI 注入方案可行**：接口在 asset、实现在 server、运行期由 Spring 回装。
- 方案 B（billing 拆依赖）动 Phase ③ 已收口面，弃。

## 3. SPI 设计定稿

### 3.1 接口（module-asset 新增）

```java
package org.openwater.asset.service;

public interface CustomerCrossDomainReader {
    /**
     * 客户 360 跨域只读段（SPI：实现由 server 启动器提供，module-asset 禁依赖 billing/payment）。
     * 返回 LinkedHashMap 含 bills/payments/icCards/icTrans 四键；无数据段=空 List 不缺键；
     * customerNo 空白→四键全空列表；实现不得抛业务异常（段缺失零异常口径）。
     */
    Map<String, Object> readSections(String customerNo);
}
```

### 3.2 实现（server 新增）

```java
package org.openwater.server.crossdomain;

@Component
public class CustomerCrossDomainReaderImpl implements CustomerCrossDomainReader {
    // 注入 BillMapper/PaymentOrderMapper/IcCardMapper/IcCardTransMapper（均为 public 接口，跨模块可见）
}
```

四段查询口径（对齐 profile 既有五段「eq customerNo + 倒序 + LIMIT 10」）：

| 段 | Mapper | 键 | 排序（实码取证） | 备注 |
|---|---|---|---|---|
| bills | BillMapper | eq customerNo | **billMonth desc**（HANDOVER 指定；实码列表用 generateTime desc，profile 语义按账单月更直观，定 billMonth desc 并备案） | status：0未缴 1已缴 2逾期 3作废（Bill 常量实码） |
| payments | PaymentOrderMapper | eq customerNo | **createTime desc**（PaymentController L60 实码同款） | payStatus：0创建 1支付中 2成功 3失败 4退款 |
| icCards | IcCardMapper | eq customerNo | **createTime desc** | status：0正常 1挂失 2注销；含挂失/低余额语义 |
| icTrans | IcCardTransMapper | **in(cardNo)**——无 customerNo 列，两步查 | **createTime desc**（IcCardServiceImpl L156 实码同款） | 取 balanceBefore/After |

- **icTrans 两步查优化**：impl 内先查一次 IcCard（eq customerNo，不带 LIMIT）——卡列表全集供 icTrans in 查询，截前 10 供 icCards 段，一次查询两用；无卡→icTrans 短路空列表，不发起 in 查询。
- 各段 LIMIT 10；`last("LIMIT 10")` 与既有五段同款。

### 3.3 CustomerServiceImpl 注入改造

- `@RequiredArgsConstructor` 增 `private final CustomerCrossDomainReader crossDomainReader;`（构造注入；server 唯一装配点保证 impl 在位，接口 javadoc 已写明 SPI 契约）。
- profile 尾部：`Map<String,Object> cross = crossDomainReader.readSections(no); if (cross != null) result.putAll(cross);`（null 防御；实现约定不抛异常）。
- 旧备案注释四处同步收口（类 javadoc L39~41/L56~57、profile L177~179 内嵌注释、module-asset pom description L31~35、CustomerService 接口 javadoc）。

## 4. 前端四 tab 定稿（词源实码修正备案）

**词源修正备案**：HANDOVER 称词源「V8/V10/V14 种子菜单」——实码取证种子菜单在 **V9（billing）/V11（payment）**（V8/V10 为 DDL、V14 为演示数据，均无菜单行）。按实码+四字风格定：

| tab | name | 词 | 词源（实码） | 列（实体真值） |
|---|---|---|---|---|
| bills | bills | **账单记录** | V9 4710「账单查询」+四字风格对齐「抄表记录」 | billNo 账单号/billMonth 账单月份/usageAmount 用水量(吨)/totalAmount 应收/paidAmount 已收/status tag |
| payments | payments | **支付记录** | V11 4810「支付管理」+HANDOVER 指定词 | paymentNo 支付单号/billNo 账单号/payAmount 金额/payChannel tag/payTime fmtTime/payStatus tag |
| icCards | icCards | **IC卡档案** | V11 4820「IC卡管理」，对齐「水表档案」 | cardNo 卡号/balance 余额/totalRecharge 累计充值/lastRechargeTime fmtTime/status tag |
| icTrans | icTrans | **交易流水** | HANDOVER 指定；V11 4826「流水查询」 | createTime fmtTime/transType tag/amount 带符号着色/balanceBefore 变动前/balanceAfter 变动后 |

- 枚举文案函数（script 区，**带域前缀防撞既有 statusText**）：billStatusText（0未缴 1已缴 2逾期 3作废，复用 billing/index.vue L122 口径）/payStatusText+payStatusType（0已创建 1支付中 2成功 3失败 4已退款，复用 payment/index.vue L127 口径）/payChannelText（wechat微信 alipay支付宝 bank银行代扣 ic IC卡 counter柜台，复用 L124 map）/cardStatusText+cardStatusType（0正常 1已挂失 2已注销，复用 iccard/index.vue L180 口径）/transTypeText（recharge充值 consume扣费）。列风格对齐既有 tab：size=small+border+max-height=320+fmtTime+el-tag effect=plain。
- **四 tab 不挂 v-perms**（定案）：v-perms 实现为 parentNode.removeChild（directives/permission.ts L24），挂 el-tab-pane 有破坏 tabs 结构风险；既有五段 tab 零挂口径一致；数据面已有 asset:customer:profile @PreAuthorize 门。备案理由如左。
- customer.ts api 层头部对账备案注释同步补一行（profile 返回扩至十段，URL 零新增）。
- 类型宽松沿用 `profileData = ref<any>({})` 既有口径，不新增 interface。

## 5. 红线

R-D2-1 V1~V15 零改动零新迁移；R-D2-2 现有端点契约不变（profile 仅增键=Map 向后兼容，唯一消费方 360 抽屉同步）；R-D2-3 模块依赖方向不变：asset 禁依赖 billing/payment（SPI 反转），billing/payment/asset 三 pom dependency 零改动；R-D2-4 verify 289 递增全绿（asset 27→29±、server 0→4±）；R-D2-5 前端 build 零错+URL 唯一事实源（无新 URL）；R-D2-6 定点 add（禁根级 -A/.）；R-D2-7 旧仓两目录零触碰；R-D2-8 中文保真（commit/注释全中文，惯例 `type(phaseN): T# 描述（要点，Px-x）`）；R-D2-9 凭据零打印（.env 不入库不回显）。

## 6. 测试与 Gate

- 新增/改造测试 6±（全 Mockito 纯内存）：
  - asset：CustomerServiceImplTest 既有 2 profile 测改（构造器加 reader mock）+新增 2（四段有数据全键断言/reader 返回 null 零异常防御）→ asset 27→29；
  - server（**新测试基建**：server pom 加 spring-boot-starter-test test-scope+新建 src/test）：impl 4 测（bills/payments/icCards 各 1 有数据+icTrans 两步查含无卡短路）→ server 0→4；
- MP 3.5.7 单测陷阱沿用先例（typed any/ReflectionTestUtils 不需要——mapper 直 mock；@Captor 测试内新建）。
- Gate：①verify 295± 全绿（13 模块计数对齐）②前端 build 零错 ③jar 启动 Flyway 仍恰 15 行 ④冒烟：admin 登录→profile(CUST-DM-001)→**十段全键矩阵**（bills/payments/icCards/icTrans 非空+键面正确；空数据客户零异常对照）⑤operator 权限面不动抽查 ⑥回收+PROGRESS 段（phase1-PROGRESS.md 尾部追加 D-A2 Wave2 Gate）+plan 全勾+tag 可选 v0.3.1（纯增量无 schema 变更；不 tag 留 v0.4.0 亦可，现场定）。

## 7. plan 编排预估

T1=spec+plan（本件）/T2=SPI 接口+server impl+CustomerServiceImpl 改造+双端测/T3=前端四 tab+build/T4=Gate。三段式逐任务（实现→spec 评审→quality 评审）。
