# QA-02 JMeter 并发与幂等测试

本目录提供可重复执行的 JMeter 计划、独立测试数据和数据库核对 SQL。

> **当前状态（2026-12-30 晚）：QA-02 主轮与 Issue #53 后续均已在真实后端执行，结果见 [`docs/test/performance.md`](../../docs/test/performance.md)。**
> 主轮在真实 MySQL 8.0.28 + Spring Boot 后端（18080）上执行 17 个场景：50/100 并发共 10 个基线在单次突发窗口口径下达到 NFR-04 数值门槛；200 并发仅运营统计稳定，登录/商品查询/下单/支付出现连接层失败；两个 100 并发定向场景通过。Issue #53 后续新增 4 个 60 秒稳态场景（登录/商品查询 × 50/100 并发，均达到 NFR-04 数值门槛），并用 6 次冷启动 A/B 验证默认 `accept-count=100` 接受队列不足是 200 并发连接拒绝的主要瓶颈证据：`accept-count=300` 时 3/3 次无连接拒绝；未修改生产代码或配置。边界（样本量、冷启动延迟、仅覆盖登录/商品查询）见报告 §9。旧 QA-04 记录保留在 `results/` 根目录；主轮与后续证据分别在 `results/qa-02-20261230/`、`results/qa-02-followup-20261230/`。

## 1. 范围

按 Issue #13 / QA-02 及 Issue #53 后续选取以下接口：

| 场景 | 接口 | 目的 |
|---|---|---|
| 登录基线 | `POST /api/v1/auth/login` | 登录吞吐与 BCrypt 成本 |
| 商品查询基线 | `GET /api/v1/items?page=1&pageSize=10` | 公开查询吞吐 |
| 下单基线 | `POST /api/v1/orders` | 订单创建吞吐 |
| 会员支付基线 | `POST /api/v1/membership/orders/{orderId}/pay` | 支付吞吐 |
| 运营统计基线 | `GET /api/v1/admin/analytics/overview` | 管理员统计查询 |
| 同商品并发下单（定向） | `POST /api/v1/orders` | 100 个账号抢同一商品，验证仅一单有效、其余 409、不超卖 |
| 同一会员订单并发支付（定向） | `POST /api/v1/membership/orders/{orderId}/pay` | 同一账号/订单并发支付，验证只生效一次 |
| 登录稳态 | `POST /api/v1/auth/login` | Issue #53：50/100 并发持续 60 秒，验证持续 TPS 与响应时间 |
| 商品查询稳态 | `GET /api/v1/items?page=1&pageSize=10` | Issue #53：50/100 并发持续 60 秒，验证持续 TPS 与响应时间 |

依赖的接口和 DTO 以 `docs/design/最小开工契约_v0.1.md` 为准。性能结果记录见 [`docs/test/performance.md`](../../docs/test/performance.md)。

## 2. 目录

```text
tests/performance/
├─ *.jmx                         9 个可直接用 JMeter 5.6 打开的计划（主轮 7 个 + Issue #53 稳态 2 个；由脚本生成，文本 diff 可评审）
├─ data/test-data.csv            200 个独立测试账号，格式 username,password,itemId,membershipOrderId
├─ scripts/generate-jmx.mjs      重新生成 9 个 JMX（改动计划后执行）
├─ scripts/summarize-jtl.mjs     按目标接口 label 汇总 JTL 指标（P90/TPS/响应码）
├─ scripts/summarize-qa02.mjs    重建主轮 17 个场景的 summary.json 与 allthreads-audit.json
├─ scripts/summarize-qa02-followup.mjs  重建 Issue #53 后续的 summary.json（读取 .jtl 或 .jtl.gz）
├─ scripts/run-cold-start-matrix.ps1    200 并发冷启动 accept-count A/B 复现脚本
├─ sql/prepare-data.sql          准备 200 账号/200 普通商品/同商品测试商品/200 有效会员/201 待支付会员单
├─ sql/verify.sql                下单与支付前后数据库核对 SQL
└─ results/                      QA-04 旧证据在根目录；QA-02 主轮在 qa-02-20261230/；Issue #53 后续在 qa-02-followup-20261230/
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

该命令会覆盖同目录的 9 个 `.jmx`，使生成器与计划保持一致。9 个文件已通过 XML 解析校验，JMeter 5.6.3 可加载并创建测试树；2026-12-30 已在真实后端上执行全部计划（主轮 50/100/200 基线共 15 个场景 + 2 个定向场景，Issue #53 后续 4 个 60 秒稳态场景与 6 次冷启动 A/B），结果见 `docs/test/performance.md`。主轮计划内 SyncTimer 使目标请求形成集合点；**未加 `-JrampUp=1` 或缺少 SyncTimer 时，不能用 `allThreads` 证明目标并发**。`steady-*.jmx` 使用线程组调度器持续运行到 `duration` 秒结束，不走单次集合点语义。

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

### 7.1 基线（50/100/200）

```powershell
$jm = "$env:JMETER_HOME\bin\jmeter.bat"
$common = @('-n', '-Jhost=localhost', '-Jport=18080')
$out = 'tests/performance/results/qa-02-20261230'

# 登录：每线程 1 次（-JrampUp=1 配合计划内 SyncTimer 形成同步集合点）
& $jm @common -t tests/performance/login-baseline.jmx -Jthreads=50 -JrampUp=1 -l "$out/login-50.jtl"
# 商品查询：每线程循环 10 次，50 线程共 500 次目标请求
& $jm @common -t tests/performance/items-baseline.jmx -Jthreads=50 -JrampUp=1 -Jloops=10 -l "$out/items-50.jtl"
# 下单：每线程独立账号/商品，每线程 1 次；运行前先执行 prepare-data.sql
& $jm @common -t tests/performance/orders-baseline.jmx -Jthreads=50 -JrampUp=1 -Jloops=1 -l "$out/orders-50.jtl"
# 会员支付：每线程独立账号/待支付单，每线程 1 次；运行前先执行 prepare-data.sql
& $jm @common -t tests/performance/membership-pay-baseline.jmx -Jthreads=50 -JrampUp=1 -Jloops=1 -l "$out/pay-50.jtl"
# 运营统计：管理员登录后循环查询 overview 10 次
& $jm @common -t tests/performance/analytics-baseline.jmx -Jthreads=50 -JrampUp=1 -Jloops=10 -l "$out/analytics-50.jtl"
```

将 `-Jthreads=50` 改为 `100`、`200` 并将输出名相应改为 `*-100.jtl`、`*-200.jtl` 即可扩展（2026-12-30 本轮即按 `login/items/orders/pay/analytics × 50/100/200` 执行 15 个场景）。**每个场景前**都必须重新执行 `prepare-data.sql`，尤其是下单/支付；200 并发不能使用未重置的 50/100 数据。下单/支付基线 CSV 只有 200 行，`threads` 不要超过 200。计划内 SyncTimer 与 `-JrampUp=1` 必须同时生效，否则 JMeter 线程可能会在目标请求前被 ramp-up 摊开，不能形成真实集合点并发。

### 7.2 定向测试

同商品并发下单（默认 100 线程，账号来自 CSV）：

```powershell
& $jm -n -Jhost=localhost -Jport=18080 -t tests/performance/same-item-concurrent-order.jmx `
  -Jthreads=100 -JrampUp=1 -JitemId=9901 `
  -l tests/performance/results/qa-02-20261230/same-item-100.jtl
```

该计划把 `200` 和 `409` 都作为允许的响应码，因此 JMeter 的“错误率”不直接代表业务失败。核对结果时必须按 JTL 的 `responseCode` 统计：`200` = 1，`409` = 线程数 - 1；其他响应码均为异常。并执行 `verify.sql` 核对订单和商品状态。2026-12-30 实测：`200:1`、`409:99`；执行后 `item 9901` 为 `LOCKED`，该商品仅 1 笔有效订单（`order 266, PENDING_CONFIRM, 88.00`），核对输出在 `qa-02-20261230/same-item-before.tsv`、`same-item-after.tsv`。

同一会员订单并发支付：

```powershell
& $jm -n -Jhost=localhost -Jport=18080 -t tests/performance/payment-idempotency.jmx `
  -Jthreads=100 -JrampUp=1 -JpayUser=perf_user_001 -JpayPassword=Campus@123 -JorderId=9999 `
  -l tests/performance/results/qa-02-20261230/payment-100.jtl
```

该计划要求每个请求都返回 `200`；随后用 `verify.sql` 核对订单状态、金额和会员有效期只顺延一次。2026-12-30 实测：`200:100`；订单 9999 仅一行 `PAID`（9.90 元），用户 9001 的会员有效期只顺延 30 天一次，`paid_at=2026-12-30 15:48:39`。核对输出在 `qa-02-20261230/payment-before.tsv`、`payment-after.tsv`；完整口径见 `docs/test/performance.md`。

### 7.3 生成聚合报告

```powershell
# 目录必须不存在；将 JTL 转为 HTML 报告（可选，2026-12-30 本轮以原始 JTL + summary.json 为证据，未生成 HTML）
& $jm -g tests/performance/results/qa-02-20261230/login-50.jtl -o tests/performance/results/qa-02-20261230/login-50-report
```

报告的 `statistics.json` 和页面中的 Avg、P90、TPS、Error% 是报告参考；同时保留原始 JTL。JS 报告的统计口径可能与 `summarize-jtl.mjs` / `summary.json` 略有差异，`docs/test/performance.md` 的数值以 `summary.json` 的按 label 统计口径为准。

### 7.4 按目标接口核对指标

下单/支付/统计计划包含登录准备请求，直接看整个报告的总体数值会把登录成本混入目标接口。建议用仓库内脚本按 JTL 的 label 过滤，输出样本数、平均响应时间、P90、TPS、JMeter 错误率和响应码分布：

```powershell
$out = 'tests/performance/results/qa-02-20261230'
node tests/performance/scripts/summarize-jtl.mjs "$out/orders-100.jtl" --label=/api/v1/orders
node tests/performance/scripts/summarize-jtl.mjs "$out/items-100.jtl" --label=/api/v1/items
node tests/performance/scripts/summarize-jtl.mjs "$out/analytics-100.jtl" --label=/api/v1/admin/analytics/overview
node tests/performance/scripts/summarize-jtl.mjs "$out/same-item-100.jtl" --label=/api/v1/orders
node tests/performance/scripts/summarize-jtl.mjs "$out/payment-100.jtl" --label=/pay
# 重建 17 个场景的完整汇总与 allThreads 审计
node tests/performance/scripts/summarize-qa02.mjs
```

- P90 采用 nearest-rank（向上取整的名次），TPS = 匹配样本数 / 首尾实际耗时秒数；
- `same-item` 目标接口的响应码必须显示 `200:1,409:<线程数-1>`；脚本的 `jmeterFailures` 为 0 不代表业务通过，因为计划启用了 `assume_success`；
- `summarize-qa02.mjs` 对连接失败样本缺失的 `allThreads` 只统计有限值，并用 `allthreads-audit.json` 记录每个场景是否达到预期并发；200 并发场景 `allThreads` 或错误率未达标必须如实写入报告，不能用配置线程数替代；
- 将脚本输出与原始 JTL 一并保留，避免手工抄错数值。

### 7.5 Issue #53 后续：60 秒持续稳态

`steady-login.jmx` 与 `steady-items.jmx` 使用线程组调度器，到达 `-Jduration` 后自动停止（默认 60 秒）；无需集合点，也不使用 `-Jloops`。登录稳态从 CSV 读取 `perf_user_*` 账号，商品查询稳态访问公开列表。复跑前确认后端（18080）已启动、MySQL 中有准备好的 200 个测试账号；建议幂等/下单类测试此前已完成数据重置。

```powershell
$jm = "$env:JMETER_HOME\bin\jmeter.bat"
$out = 'tests/performance/results/qa-02-followup-20261230/steady'
# 登录稳态：50/100 并发、持续 60 秒
& $jm -n '-Jhost=localhost' -Jport=18080 -t tests/performance/steady-login.jmx `
  -Jthreads=50 -Jduration=60 -JrampUp=1 '-JdataFile=tests/performance/data/test-data.csv' `
  -l "$out/steady-login-50.jtl"
& $jm -n '-Jhost=localhost' -Jport=18080 -t tests/performance/steady-login.jmx `
  -Jthreads=100 -Jduration=60 -JrampUp=1 '-JdataFile=tests/performance/data/test-data.csv' `
  -l "$out/steady-login-100.jtl"
# 商品查询稳态：50/100 并发、持续 60 秒
& $jm -n '-Jhost=localhost' -Jport=18080 -t tests/performance/steady-items.jmx -Jthreads=50 -Jduration=60 -JrampUp=1 -l "$out/steady-items-50.jtl"
& $jm -n '-Jhost=localhost' -Jport=18080 -t tests/performance/steady-items.jmx -Jthreads=100 -Jduration=60 -JrampUp=1 -l "$out/steady-items-100.jtl"

# 汇总后续结果（优先读 .jtl，不存在时读 .jtl.gz；目录默认为 qa-02-followup-20261230）
node tests/performance/scripts/summarize-qa02-followup.mjs
```

- 2026-12-30 后续实测：登录 50 并发 22214 样本/平均 133.7ms/P90 191ms/TPS 370.34/错误率 0%，登录 100 并发 22608 样本/262.9ms/422ms/376.73/0%；商品 50 并发 126575 样本/23.4ms/25ms/2110.71/0%，商品 100 并发 129909 样本/45.8ms/48ms/2165.4/0%。四个场景均达到 NFR-04 数值门槛，`allThreads` 最大值分别为 50/100。以上为 60 秒窗口结果，不代表长时间稳定性。
- 已提交的 4 个稳态 JTL 为 gzip 压缩的 `.jtl.gz`（解压后与原始 JTL 字节一致）；`summarize-qa02-followup.mjs` 会自动读取。日志 `*-jmeter.log` 按 `.gitignore` 仅本地保留。
- `steady-resources.csv` 为同批运行的进程级资源采样（系统 CPU、Java 进程 CPU 秒、WorkingSet、JVM 线程数），不包含 Tomcat/Hikari 内部计数；结论边界见 `docs/test/performance.md` §9。

### 7.6 Issue #53 后续：200 并发冷启动 accept-count A/B

`run-cold-start-matrix.ps1` 每次启动全新 JVM，等待 `/api/v1/health` 后立即运行 200 线程、rampUp=1 的登录计划，比较 `server.tomcat.accept-count=100` 与 `300`（同时固定 `--server.tomcat.max-connections=8192 --server.tomcat.threads.max=200`）。**运行前必须先停止 18080 上现有后端**；脚本每个 run 结束后强制停止它启动的 Java 进程，并等待端口释放。

```powershell
# 示例：按本机实际路径设置 JDK/JMeter；数据库默认 127.0.0.1:3308/campus_loop
$env:JAVA_HOME = 'C:\path\to\jdk-21'
$env:JMETER_HOME = 'C:\path\to\apache-jmeter-5.6.3'
$env:CAMPUS_LOOP_DB_URL = 'jdbc:mysql://127.0.0.1:3308/campus_loop?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false'
powershell -NoProfile -ExecutionPolicy Bypass -File tests/performance/scripts/run-cold-start-matrix.ps1 -AcceptCounts '100,300' -Runs 3 -Threads 200
# 默认 OutRoot 为 results/qa-02-followup-20261230/cold-start；复跑前先备份，
# 或传 -OutRoot 指向新的空目录，避免覆盖已提交的 6 组证据。
node tests/performance/scripts/summarize-qa02-followup.mjs
```

- 2026-12-30 后续实测：`accept-count=100` 三次冷启动中两次连接拒绝（20/200、22/200 样本），`accept-count=300` 三次均无连接拒绝；失败均为 `HttpHostConnectException`（HTTP 连接建立阶段），后端日志未见 ERROR。证据在 `results/qa-02-followup-20261230/cold-start/accept-{100,300}/run-{1,2,3}/`，含 `login-200.jtl`、`backend.out.txt`、`backend.err.txt`、`jmeter.out.txt`。
- 证据来源：上述 6 次冷启动 A/B 由早期本地辅助脚本 `local-backend\cold-start-matrix.ps1`（未纳入仓库）执行；各次 `jmeter.out.txt`（UTF-16LE）记录了该脚本路径，证据目录中没有 `cold-start-manifest.json`。仓库内 `run-cold-start-matrix.ps1` 是固化复现脚本，本次仅用 `accept-count=100` 冒烟 1 次（临时输出已删）；重跑会生成 manifest，但现有 6 次证据不能视为由仓库脚本直接产出。测试基线为 `e392742`，PR base `1765a0f` 仅多 #55 的 QA-01 测试/文档改动，运行代码等价。
- 该实验只改命令行 Tomcat 参数、未改应用代码或生产配置；每组 3 次、单接口、单机，属于主要瓶颈证据而非穷尽证明；`accept-count=300` 的冷启动延迟仍可达 5.12s。详见 `docs/test/performance.md` §9。

## 8. 证据清单

每个场景至少保存：

- 原始 `.jtl`（主轮 17 个均在 `results/qa-02-20261230/`）；Issue #53 后续 4 个稳态 JTL 为 `results/qa-02-followup-20261230/steady/*.jtl.gz`，6 次冷启动 JTL 在 `results/qa-02-followup-20261230/cold-start/accept-{100,300}/run-{1,2,3}/`；
- `summary.json`（按目标接口统计的样本数、平均、P90、TPS、错误率、响应码分布、起止时间、判定）和主轮 `allthreads-audit.json`（真实 `allThreads` 审计）；后续稳态/冷启动汇总见 `results/qa-02-followup-20261230/summary.json`；
- 每次 `prepare-data.sql` 的执行日志（`prepare-*.log`）及 JMeter 控制台/JMeter 日志（`*.log` 按 `.gitignore` 仅本地保留，不提交）；后续冷启动每组保留 `backend.out.txt`、`backend.err.txt`、`jmeter.out.txt`，稳态资源见 `steady-resources.csv`；
- 2 个定向场景的数据库执行前后核对 TSV（`same-item-before/after.tsv`、`payment-before/after.tsv`）；
- 执行时间、Git 提交、线程数、Ramp-up、循环数/持续时长、主机和端口；
- 失败请求与原因（主轮 200 并发失败见 `summary.json` 与本说明第 4 节；后续冷启动失败见 `cold-start/` 与 `performance.md` §9.3）。

JMeter HTML 报告/`statistics.json` 为可选辅助证据，本轮未生成；以原始 JTL 和上述汇总为准。`docs/test/performance.md` 只记录实际运行得到的数据，遇到失败按 Issue 如实记录，不用设计值代替实测值。
