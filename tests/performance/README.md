# QA-02 JMeter 并发与幂等测试

本目录提供可重复执行的 JMeter 计划、独立测试数据和数据库核对 SQL。

> **当前状态（2026-12-28）：脚本与数据准备已就绪，真实执行被阻塞。**
> `A-01` 登录、`B-01` 商品查询、`C-02` 下单接口尚未合并到 `main`，当前后端无法完成登录、商品查询和下单。因此 **50–200 并发基线、同一商品并发下单、同一会员订单并发支付均尚未对真实后端执行**，`docs/test/performance.md` 中不得填写任何设计值或估算值。依赖合并后按本文件执行并回填实测结果。

## 1. 范围

按 Issue #13 / QA-02 选取以下接口：

| 场景 | 接口 | 目的 |
|---|---|---|
| 登录基线 | `POST /api/v1/auth/login` | 登录吞吐与 BCrypt 成本 |
| 商品查询基线 | `GET /api/v1/items?page=1&pageSize=10` | 公开查询吞吐 |
| 下单基线 | `POST /api/v1/orders` | 订单创建吞吐 |
| 会员支付基线 | `POST /api/v1/membership/orders/{orderId}/pay` | 支付吞吐 |
| 运营统计基线 | `GET /api/v1/admin/analytics/overview` | 管理员统计查询 |
| 同商品并发下单（定向） | `POST /api/v1/orders` | 100 个账号抢同一商品，验证仅一单有效、其余 409、不超卖 |
| 同一会员订单并发支付（定向） | `POST /api/v1/membership/orders/{orderId}/pay` | 同一账号/订单并发支付，验证只生效一次 |

依赖的接口和 DTO 以 `docs/design/最小开工契约_v0.1.md` 为准。性能结果记录见 [`docs/test/performance.md`](../../docs/test/performance.md)。

## 2. 目录

```text
tests/performance/
├─ *.jmx                         7 个可直接用 JMeter 5.6 打开的计划（由脚本生成，文本 diff 可评审）
├─ data/test-data.csv            200 个独立测试账号，格式 username,password,itemId,membershipOrderId
├─ scripts/generate-jmx.mjs      重新生成 JMX（改动计划后执行）
├─ scripts/summarize-jtl.mjs     按目标接口 label 汇总 JTL 指标（P90/TPS/响应码）
├─ sql/prepare-data.sql          准备 200 账号/200 普通商品/同商品测试商品/200 有效会员/201 待支付会员单
├─ sql/verify.sql                下单与支付前后数据库核对 SQL
└─ results/                      原始 JTL、HTML 报告、数据库输出；执行前保持为空
```

## 3. 环境

- JDK 21，Spring Boot 后端使用外置 MySQL 8。
- JMeter **5.6.3**（本机路径示例：`%JMETER_HOME%\bin\jmeter.bat`；Linux/macOS 使用 `jmeter`）。
- MySQL 8.0.x，数据库 `campus_loop`。
- 后端默认端口 `8080`；本机验证使用 `18080`，故命令中显式传 `-Jport=18080`。JMX 默认值为 `8080`。
- 测试账号密码为演示密码 `Campus@123`，不得用于生产。

### Windows 命令行注意

本机实测在 PowerShell 中给 `jmeter.bat` 传 `-Jhost=127.0.0.1` 会被 JMeter 拆成 `Unknown arg: .0.0.1`。本机运行统一使用 `-Jhost=localhost`；如需测远程带点 IP，请直接修改 JMX 的 HTTP 默认值或改用 `-Jhost=localhost` 配合主机映射。

## 4. 数据准备（可重复执行）

先确认已执行 `deploy/sql/001_schema.sql` 和 `deploy/sql/002_seed.sql`。`002_seed.sql` 中仍保留旧的 99.00 元年度会员演示记录；`verify.sql` 的收入核对只聚焦本轮测试订单，不能把旧演示收入算成本轮结果。

```powershell
# 使用应用实际连接的数据库实例；本机 root 无密码时去掉 -p
mysql --default-character-set=utf8mb4 -h 127.0.0.1 -P 3307 -u root -p campus_loop < tests/performance/sql/prepare-data.sql
```

准备脚本只清理/重建预留范围，不影响演示账号：

- 账号 `9001–9200`：`perf_user_001`～`perf_user_200`，均为 ACTIVE；
- 普通商品 `9001–9200`，对接独立下单基线；
- 同商品测试商品 `9901`，对接同商品并发下单；
- 有效会员记录 `9301–9500`，对应 200 个账号；
- 待支付会员单 `9001–9200`，对接会员支付基线；
- 待支付会员单 `9999`，归属 `perf_user_001`，对接支付幂等定向测试。

准备完成后预期：

```sql
SELECT COUNT(*) FROM sys_user WHERE id BETWEEN 9001 AND 9200;                 -- 200
SELECT COUNT(*) FROM item WHERE (id BETWEEN 9001 AND 9200) OR id = 9901;      -- 201
SELECT COUNT(*) FROM membership_order WHERE status = 'PENDING';               -- 201（含 9999）
```

## 5. 生成计划

修改 `scripts/generate-jmx.mjs` 后执行：

```powershell
node tests/performance/scripts/generate-jmx.mjs
```

该命令会覆盖同目录的 7 个 `.jmx`，使生成器与计划保持一致。7 个文件已通过 XML 解析校验，JMeter 5.6.3 可加载并创建测试树；在本机临时 mock 上以 2 线程逐一跑通全部 7 个计划（均无断言失败，mock 结果不作性能/一致性证据）。

## 6. 启动条件

真实执行前必须满足：

1. 后端以当前 `main` 启动，且能成功连接 MySQL；
2. `A-01` 登录、`B-01` 商品查询、`C-02` 下单、`D-01` 会员支付与 `D-02` 统计接口均已合并且部署在同一实例；
3. 管理员账号 `admin / Campus@123` 可登录，测试账号可登录；
4. 已执行 `prepare-data.sql`，并保留执行后的数据库快照账号/订单状态。

建议启动前记录 `git rev-parse HEAD`、JDK/MySQL/JMeter 版本、操作系统、后端端口和数据库端口，写入 `docs/test/performance.md`。

## 7. 执行命令

以下命令在仓库根目录执行；`$jm` 替换为你的 JMeter 可执行文件。每次运行都使用新的 JTL 文件名，避免覆盖旧证据。

**数据消耗提醒：** 下单基线、会员支付基线、同商品并发下单和支付幂等测试都会消耗 `prepare-data.sql` 准备的预留账号/商品/订单；因此在**每一次**运行这些计划之前都必须重新执行 `prepare-data.sql`（会重置 9001–9200、9901、9999 的预留数据），否则 50 并发跑完后再跑 100 并发会因账号/商品/订单已被消耗而出现大量业务失败。登录、商品查询、运营统计不消耗测试数据，但为排除脏数据影响，也应在每轮开始前确认数据库状态。**不要用 50 并发跑完的数据直接跑 100/200 并发后宣称得到对应并发结果。**

### 7.1 基线（先 50、再 100，稳定后尝试 200）

```powershell
$jm = "$env:JMETER_HOME\bin\jmeter.bat"
$common = @('-n', '-Jhost=localhost', '-Jport=18080')

# 登录：50/100 个线程，每线程 1 次
& $jm @common -t tests/performance/login-baseline.jmx -Jthreads=50 -JrampUp=10 -l tests/performance/results/login-50.jtl
& $jm @common -t tests/performance/login-baseline.jmx -Jthreads=100 -JrampUp=20 -l tests/performance/results/login-100.jtl

# 商品查询：每线程 10 次，50 线程约 500 次请求
& $jm @common -t tests/performance/items-baseline.jmx -Jthreads=50 -JrampUp=10 -Jloops=10 -l tests/performance/results/items-50.jtl

# 下单：每线程独立账号/商品，执行 1 次
& $jm @common -t tests/performance/orders-baseline.jmx -Jthreads=50 -JrampUp=10 -l tests/performance/results/orders-50.jtl

# 会员支付：每线程独立账号/待支付单，执行 1 次
& $jm @common -t tests/performance/membership-pay-baseline.jmx -Jthreads=50 -JrampUp=10 -l tests/performance/results/pay-50.jtl

# 运营统计：管理员线程登录 1 次，内层循环查询 overview 10 次
& $jm @common -t tests/performance/analytics-baseline.jmx -Jthreads=50 -JrampUp=10 -Jloops=10 -l tests/performance/results/analytics-50.jtl
```

将线程数改为 `100`、`200` 并另存 JTL 即可扩展；200 并发必须先确认 50/100 稳定，且不能篡改记录。下单/支付基线的 CSV 只有 200 行，`threads` 不要超过 200；如跑 200 并发，使用 `-Jthreads=200` 且每线程 1 次。

### 7.2 定向测试

同商品并发下单（默认 100 线程，账号来自 CSV）：

```powershell
& $jm -n -Jhost=localhost -Jport=18080 -t tests/performance/same-item-concurrent-order.jmx `
  -Jthreads=100 -JrampUp=1 -JitemId=9901 `
  -l tests/performance/results/same-item-100.jtl
```

该计划把 `200` 和 `409` 都作为允许的响应码，因此 JMeter 的“错误率”不直接代表业务失败。核对结果时必须按 JTL 的 `responseCode` 统计：`200` = 1，`409` = 线程数 - 1；其他响应码均为异常。并执行 `verify.sql` 核对订单和商品状态。

同一会员订单并发支付：

```powershell
& $jm -n -Jhost=localhost -Jport=18080 -t tests/performance/payment-idempotency.jmx `
  -Jthreads=100 -JrampUp=1 -JpayUser=perf_user_001 -JpayPassword=Campus@123 -JorderId=9999 `
  -l tests/performance/results/payment-idempotency-100.jtl
```

该计划要求每个请求都返回 `200`；随后用 `verify.sql` 核对订单状态、金额和会员有效期只顺延一次。

### 7.3 生成聚合报告

```powershell
# 目录必须不存在；将 JTL 转为 HTML 报告
& $jm -g tests/performance/results/login-50.jtl -o tests/performance/results/login-50-report
```

报告的 `statistics.json` 和页面中的 Avg、P90、TPS、Error% 是报告参考；同时保留原始 JTL。

### 7.4 按目标接口核对指标

下单/支付/统计计划包含登录准备请求，直接看整个报告的总体数值会把登录成本混入目标接口。建议用仓库内脚本按 JTL 的 label 过滤，输出样本数、平均响应时间、P90、TPS、JMeter 错误率和响应码分布：

```powershell
node tests/performance/scripts/summarize-jtl.mjs tests/performance/results/orders-100.jtl --label=/api/v1/orders
node tests/performance/scripts/summarize-jtl.mjs tests/performance/results/same-item-100.jtl --label=/api/v1/orders
node tests/performance/scripts/summarize-jtl.mjs tests/performance/results/payment-idempotency-100.jtl --label=/pay
```

- P90 采用 nearest-rank（向上取整的名次），TPS = 匹配样本数 / 首尾实际耗时秒数；
- `same-item` 目标接口的响应码必须显示 `200:1,409:<线程数-1>`；脚本的 `jmeterFailures` 为 0 不代表业务通过，因为计划启用了 `assume_success`；
- 将脚本输出与原始 JTL 一并保留，避免手工抄错数值。

## 8. 证据清单

每个场景至少保存：

- 原始 `.jtl`；
- JMeter 生成的 HTML/`statistics.json` 聚合报告；
- `summarize-jtl.mjs` 的目标接口指标输出（含响应码分布）；
- 数据库执行前后的 `verify.sql` 输出；
- 执行时间、Git 提交、线程数、Ramp-up、持续时间、循环数、主机和端口；
- 失败请求与原因（如有）。

`docs/test/performance.md` 只记录实际运行得到的数据。遇到失败或阻塞按 Issue 如实记录，不用设计值代替实测值。
