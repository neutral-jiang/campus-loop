# QA-02 并发与性能测试报告

**项目：** 校园循环经济交易平台（`campus-loop`）  
**任务：** Issue #13 / QA-02（指导书第 8 题）；后续 Issue #53（200 并发根因验证与持续稳态测试）
**责任人：** 高泽
**执行日期：** 2026-12-30（Asia/Shanghai）
**测试基线：** QA-02 主轮 `feat/qa-02-performance-final`（基于 main `0b62f0ac7c37079340d9eef5a182862049c0cf97`）；#53 后续 `feat/qa-02-followup-53`（基于 main `e392742`；PR #56 提交时 base 已到 `1765a0f`，合并前因 #54 的 `docs/ai/QA-02.md` 文档合并更新为 `6b7ac87`；期间仅有 #54/#55 测试/文档改动，无生产代码差异，运行代码等价）

> **QA-02 主轮结论摘要：** 本次在真实 Spring Boot 3.3.5 + MySQL 8.0.28 上重跑 15 个基线场景和 2 个定向场景。`allThreads` 证明 50/100 并发基线真实达到目标并发；**50/100 共 10 个场景在本轮单次并发窗口口径下，平均响应、P90、TPS、错误率均达到 NFR-04 数值门槛**（登录/下单/支付为单次突发窗口 TPS，未做长时间稳态压测，见 §3.1）。**200 并发 5 个场景中仅运营统计稳定，登录/商品查询/下单/支付 4 个场景出现连接层失败（4.65%–46%）**，如实记录为未全部通过；两个 100 并发定向测试均通过：同一商品仅 1 单有效且其余 409，同一会员单支付仅生效一次、只延期 30 天。详细原始 JTL、逐场景时间和汇总见 `tests/performance/results/qa-02-20261230/`。
>
> **#53 后续结论摘要（2026-12-30 晚）：** 在 50/100 并发、持续 60 秒的稳态测试（默认 `accept-count=100`）中，登录与商品查询共 4 个场景平均响应、P90、TPS、错误率均达到 NFR-04，`allThreads` 达到 50/100；登录持续 TPS 370.34/376.73，商品查询 2110.71/2165.4，均高于 30。200 并发冷启动 A/B：`accept-count=100` 三次中两次连接拒绝（10%/11%），`accept-count=300` 三次均无拒绝；结合 `HttpHostConnectException`、后端日志无 ERROR 与资源采样，支持默认接受队列不足为主要瓶颈。该实验每组仅 3 次、仅覆盖登录接口冷启动及两个核心接口的 60 秒稳态，未修改生产配置。详见 §9。
>
> 说明：本报告 2026-12-28 初稿是在依赖未合入时的“未执行”准备稿；初稿/QA-04 当时的低并发问题（旧 JTL `allThreads` 最大仅 1–2）已在本轮修复测试触发方式后重测，历史记录保留在 [`QA-02_并发性能实测_2026-12-30.md`](QA-02_并发性能实测_2026-12-30.md) 与 `tests/performance/results/` 根目录，不用旧数据冒充本轮结果。§9 为 #53 后续，不改写主轮原始数据。

## 1. 测试目标与 NFR-04

依据 `docs/requirements/需求规格说明书_v0.9.md` NFR-04（目标，不是既成事实）：

| 并发 | 目标 |
|---|---|
| 50 | 平均响应 ≤ 1.5 s、P90 ≤ 2 s、TPS ≥ 30、错误率 ≤ 1% |
| 100 | 平均响应 ≤ 2.5 s、P90 ≤ 3 s、TPS ≥ 30、错误率 ≤ 2% |
| 200 | 验证稳定性与一致性，不稳定如实记录，不设硬性通过阈值 |

报告要求记录平均响应时间、P90、TPS、错误率、并发数、环境，并给出至少一个核心接口优化前后对比，或说明未优化的实测依据。本报告均已记录；QA-02 主轮未修改应用代码、数据库索引、连接池或 Tomcat 参数，故无应用优化前后对比（见 §5.2）。#53 后续仅在命令行做 `server.tomcat.accept-count` 100/300 的 A/B 验证，未改动生产配置或应用代码。

## 2. 测试环境与数据

| 项目 | 值 |
|---|---|
| 操作系统 | Windows 11（NT 10.0.26300.0） |
| JDK | OpenJDK 21.0.13.1 LTS（Temurin-21.0.13.1+2） |
| 应用 | Spring Boot 3.3.5；`campus-loop-backend-0.1.0-SNAPSHOT.jar`；端口 18080 |
| 数据库 | MySQL 8.0.28（独立实例，`127.0.0.1:3308`，数据库 `campus_loop`，root 无密码） |
| JMeter | 5.6.3（本机 `local-backend/toolchain/apache-jmeter-5.6.3`） |
| Node | v24.22.0（生成 JMX / 汇总 JTL） |
| 后端启动变量 | `CAMPUS_LOOP_DB_URL=jdbc:mysql://127.0.0.1:3308/campus_loop?...`；`CAMPUS_LOOP_SERVER_PORT=18080` |
| 执行时间 | QA-02 主轮 2026-12-30 15:47:14–15:48:41；#53 后续冷启动矩阵 19:03–19:04、稳态 19:06–19:12（Asia/Shanghai）；各场景目标请求起止时间见各自的 `summary.json` |
| Git 基线 | QA-02 主轮：main `0b62f0ac7c37079340d9eef5a182862049c0cf97`（PR #48 已合入，160 tests 基线）；#53 后续：`feat/qa-02-followup-53`（基于 main `e392742`） |
| 测试数据 | 200 个 `perf_user_001..200`（密码 `Campus@123`，演示用）；201 个商品（含 9901）；201 个待支付会员单（含 9999）；每次消耗性场景前执行 `tests/performance/sql/prepare-data.sql` 重置 |
| 运行目录 | JMeter 从仓库根 `campus-loop` 执行，确保 CSV 的相对路径 `tests/performance/data/test-data.csv` 生效 |

测试前 `mvn -s local-backend/settings.xml -o verify` 在 JDK 21 下通过：**160 tests，0 failures/errors/skipped，JaCoCo 103 个类门禁通过**（日志在本地 `local-backend/qa02-backend-verify.log`，非仓库内文件）。主轮与后续均未修改生产代码。`tests/performance/scripts/generate-jmx.mjs` 生成 9 个 JMX（原有 7 个计划 + `steady-login.jmx`/`steady-items.jmx`）；#53 后续为生成器加入 scheduler/duration 可选参数并重新生成 7 个原计划，使主轮与后续计划保持同源（见 §3、§9）。

## 3. 场景设计与并发形成方式

9 个计划见 `tests/performance/`（下表的 7 个计划 + §9 的两个稳态计划），执行说明见 [`tests/performance/README.md`](../../tests/performance/README.md)。

| 场景 | 计划 | 并发与请求 | 判定 |
|---|---|---|---|
| 登录基线 | `login-baseline.jmx` | 50/100/200 线程，ramp-up 1 s；每线程 1 次登录；CSV 后加 SyncTimer | 目标接口 200；按响应数据提取 `data.token` |
| 商品查询基线 | `items-baseline.jmx` | 50/100/200 线程；每线程循环 10 次（`-Jloops=10`）；每轮请求前 SyncTimer | 200；样本数 = 线程数 × 10 |
| 下单基线 | `orders-baseline.jmx` | 50/100/200 线程；每线程独立账号/商品；登录后 SyncTimer 再下单 | 下单 200，仅统计 `POST /api/v1/orders` |
| 会员支付基线 | `membership-pay-baseline.jmx` | 50/100/200 线程；每线程独立账号/待支付单；登录后 SyncTimer 再支付 | 支付 200，仅统计 `/pay` |
| 运营统计基线 | `analytics-baseline.jmx` | 50/100/200 线程；管理员登录后循环 10 次查询；每轮 SyncTimer | `GET /api/v1/admin/analytics/overview` 200 |
| 同商品并发下单 | `same-item-concurrent-order.jmx` | 100 线程、商品 9901、SyncTimer 同步 100 个下单请求 | 仅 1 个 200、其余 99 个 409；DB 仅 1 单有效且商品 LOCKED |
| 同一会员订单并发支付 | `payment-idempotency.jmx` | 100 线程、同一账号/订单 9999、SyncTimer | 全部 200；DB 该单仅 1 行 PAID/9.90 元，只延期一次 |

**测试触发方式的修正（本轮主要变更）：** QA-04 此前执行的旧计划中，15 个基线的 ramp-up 为 10/20/40 s 且每线程只发一次请求，JTL `allThreads` 最大仅 1–2，所以当时登录/下单/支付 TPS≈5 且未形成 50/100/200 并发。本轮在 `generate-jmx.mjs` 给各基线的目标请求（登录/下单/支付的登录准备后、商品查询/运营统计的每轮请求前）加入 `SyncTimer` 集合点，并把默认 `-JrampUp` 改为 1；重新生成的 7 个 JMX 均只有一个集合点，线程数由 `-Jthreads` 控制，循环次数由 `-Jloops` 控制。`allthreads-audit.json` 证明 50/100 基线以及 200 中成功样本的 `allThreads` 最大值达到对应线程数（200 支付场景因连接失败样本无 `allThreads` 列，成功样本观测最大为 159，见 §4.2）。

#53 后续在 `generate-jmx.mjs` 为 ThreadGroup 增加 `scheduler`/`duration` 可选参数，并新增两个持续稳态计划：`steady-login.jmx`（CSV 账号循环登录）与 `steady-items.jmx`（循环公开商品列表），命令使用 `-Jthreads=50|100 -Jduration=60 -JrampUp=1`，无集合点、循环至调度器停止。这两个计划用于 §9 的持续吞吐验证，不复用主轮单次突发结果。

### 3.1 指标计算方法

- 使用 `tests/performance/scripts/summarize-jtl.mjs` 按目标接口 label 过滤登录准备请求；P90 为 nearest-rank；TPS = 匹配目标样本数 ÷ 首尾样本实际耗时（秒）；错误率 = JMeter `success=false` 的样本数 ÷ 样本数。`summary.json` 由合并评审的 `tests/performance/scripts/summarize-qa02.mjs` 生成，并对 `summarize-jtl.mjs` 抽查结果（如 login-50 平均 159.5 ms、P90 202 ms、TPS 226.24）一致。
- `allThreads` 为 JMeter 线程活动数，用于判断是否形成目标并发，不是服务端同时在处理的请求数独立测量。连接失败样本的 JTL 可能缺 `allThreads` 字段，故 200 并发场景按成功样本记录 `allThreads` 最大值，不把该值冒充完整的服务端并发观测。
- 登录/下单/支付基线每线程 1 次目标请求，因此其 TPS 是同步并发请求窗口内的**突发吞吐**（窗口 0.08–0.60 s），不是长时间稳态压测值；商品查询/运营统计每线程循环 10 次形成多轮请求。未额外执行长时间稳态循环压测，本文不把 TPS 数字表述为“长时间持续 TPS”，避免与 NFR 中“持续吞吐”混同；原始窗口时间保存在 `summary.json`。50/100 各场景的突发 TPS 均在 182–1938 之间，远高于 30。

## 4. 实测结果

### 4.1 基线指标（目标接口 label，不含登录准备请求）

| 场景 | 并发线程 | 样本数 | allThreads max（成功样本） | 平均(ms) | P90(ms) | TPS | 错误率 | 响应码分布 | 目标请求开始（+08:00） | 判定 |
|---|---:|---:|---:|---:|---:|---:|---:|---|---|---|
| 登录 | 50 | 50 | 50 | 159.5 | 202 | 226.24 | 0% | 200:50 | 15:47:27 | 通过 |
| 登录 | 100 | 100 | 100 | 247.3 | 358 | 258.40 | 0% | 200:100 | 15:47:31 | 通过 |
| 登录 | 200 | 200 | 200 | 249.1 | 402 | 495.05 | 46% | 200:108；连接拒绝:92 | 15:47:35 | 不稳定 |
| 商品查询 | 50 | 500 | 50 | 71.9 | 71 | 510.20 | 0% | 200:500 | 15:47:40 | 通过 |
| 商品查询 | 100 | 1000 | 100 | 49.4 | 78 | 1135.07 | 0% | 200:1000 | 15:47:45 | 通过 |
| 商品查询 | 200 | 2000 | 200 | 77.5 | 124 | 1375.52 | 4.65% | 200:1907；连接拒绝:93 | 15:47:49 | 不稳定 |
| 下单 | 50 | 50 | 50 | 237.3 | 274 | 182.48 | 0% | 200:50 | 15:47:55 | 通过 |
| 下单 | 100 | 100 | 100 | 101.6 | 167 | 526.32 | 0% | 200:100 | 15:48:00 | 通过 |
| 下单 | 200 | 200 | 200 | 103.3 | 214 | 775.19 | 44% | 200:112；401:88 | 15:48:04 | 不稳定 |
| 会员支付 | 50 | 50 | 50 | 71.1 | 98 | 505.05 | 0% | 200:50 | 15:48:08 | 通过 |
| 会员支付 | 100 | 100 | 100 | 76.1 | 122 | 729.93 | 0% | 200:100 | 15:48:13 | 通过 |
| 会员支付 | 200 | 200 | 159（见说明） | 61.0 | 144 | 1117.32 | 36.5% | 200:127；401:73 | 15:48:17 | 不稳定 |
| 运营统计 | 50 | 500 | 50 | 19.4 | 29 | 1706.48 | 0% | 200:500 | 15:48:21 | 通过 |
| 运营统计 | 100 | 1000 | 100 | 29.6 | 45 | 1937.98 | 0% | 200:1000 | 15:48:25 | 通过 |
| 运营统计 | 200 | 2000 | 200 | 50.6 | 81 | 2036.66 | 0% | 200:2000 | 15:48:30 | 稳定（无硬阈值） |

**达标判定：**

- **50 并发：** 5 个场景平均 19.4–237.3 ms（≤1500 ms）、P90 29–274 ms（≤2000 ms）、TPS 182.48–1706.48（≥30）、错误率 0%（≤1%），**全部达到 NFR-04 目标**；allThreads max=50 证明形成 50 并发。
- **100 并发：** 5 个场景平均 29.6–247.3 ms（≤2500 ms）、P90 45–358 ms（≤3000 ms）、TPS 258.40–1937.98（≥30）、错误率 0%（≤2%），**全部达到 NFR-04 目标**；allThreads max=100。
- **200 并发：** 运营统计 2000 样本全部 200、错误 0%，稳定；**登录/商品查询/下单/会员支付 4 个场景不稳定**，错误率分别为 46%、4.65%、44%、36.5%。登录/商品查询的直接失败是 JMeter `HttpHostConnectException: Connection refused`；下单/支付的 401 来自其登录准备请求在集合点同时发出时被同一连接拒绝波及（目标请求未获有效 token）。因此**不能宣称 200 并发全部通过**；按 NFR-04 “200 并发仅作稳定性/一致性，不稳定如实记录”处理。

**200 失败观察与边界：** JMeter 汇总的失败消息均为 `Non http response code: org.apache.http.conn.HttpHostConnectException`（登录/商品查询）；失败发生时间与 200 个线程在集合点释放的瞬间一致。后端标准输出/应用日志仅见启动日志、未见应用层 ERROR 或业务异常；失败属于 HTTP 连接建立阶段，而非接口返回 4xx/5xx。当时判断可能原因是瞬时 200 个连接超过操作系统/Tomcat 默认连接接受队列（Spring Boot/Tomcat 默认 `accept-count=100`）或线程/连接资源瞬时不足；**主轮未调整 `server.tomcat.accept-count` 等参数验证，仅列为疑似原因，也不修改生产配置掩盖失败**。该疑点已在 #53 后续通过 `accept-count=100/300` 冷启动 A/B 验证，见 §9.3；本节保留主轮原始观察。200 并发一致性场景如需结论，还应补 200 并发下业务状态核对（本节 200 仅记录稳定性，未做 DB 前后核对）。

**会员支付 200 的 allThreads：** 支付计划 200 线程配置、SyncTimer 集合点；由于 73 个连接失败样本未写 `allThreads`，成功样本观察最大为 159，160–200 的活动线程数无法从 JTL 证实。表格如实填写 159，不用理论线程数替代观测值。

### 4.2 定向并发测试（目标有效并发 100）

| 场景 | 目标样本 | allThreads max | 平均(ms) | P90(ms) | TPS | 响应码分布 | 判定 |
|---|---:|---:|---:|---:|---:|---|---|
| 同一商品并发下单（商品 9901） | 100 | 100 | 46.1 | 64 | 1315.79 | 200:1、409:99 | 通过 |
| 同一会员订单并发支付（订单 9999） | 100 | 100 | 28.0 | 38 | 2127.66 | 200:100 | 通过 |

**数据库前后核对（原始输出在 `qa-02-20261230/`，MySQL 客户端 UTF-16LE 输出，字段解释见 `results/README.md`）：**

- **同一商品 9901：** 运行前 `item 9901 = ON_SALE`、该商品订单 `BEFORE_COUNT=0`；运行后 `item 9901 = LOCKED`、`AFTER_COUNT order_count=1, valid_order_count=1`、`AFTER_ROWS order_id=266 PENDING_CONFIRM item_id=9901 price=88.00`。100 个同步请求仅 1 个成功锁单，其余 99 个 409，无超卖/重复有效订单。证据：`same-item-before.tsv`、`same-item-after.tsv`。
- **同一会员订单 9999：** 运行前 `9999=PENDING`（`valid_until/paid_at=NULL`），用户 9001 的已支付单 9301 有效期至 `2027-01-28 15:48:37`；运行后 `9999=PAID`，金额 `9.90`，`paid_at=2026-12-30 15:48:39`，`9999 valid_until=2027-02-27 15:48:37`；`POST_PAID` 同时显示 9301 有效期保持 `2027-01-28 15:48:37`、9999 为 `2027-02-27 15:48:37`；`COUNT paid_order_count=1, user_count=1, paid_amount=9.90`。即 100 个并发支付只产生 1 行 PAID、只延期 30 天一次。证据：`payment-before.tsv`、`payment-after.tsv`。

定向测试启用 JMeter `assume_success` 对 409 的容忍，因此同商品的 JMeter 错误率为 0 不代表全部业务成功；正式结论以 JTL `responseCode` 分布和上述 MySQL 前后查询为准。

## 5. 优化说明与风险

### 5.1 本轮对测试工具的修正（非应用性能优化）

- 修正 `tests/performance/scripts/generate-jmx.mjs`：基线默认 `rampUp` 从 10/20/40 改为 1（`${__P(rampUp,1)}`）；登录/下单/支付在登录准备后、目标请求前加 `SyncTimer`，商品查询/运营统计在每轮请求前加 `SyncTimer`；重新生成 7 个 JMX。这样 JMeter 线程在集合点同时释放，目标请求可达设定的 50/100/200 并发。
- 该修正只改变“如何产生并发”的测试脚本，不改变后端代码、SQL 索引、连接池、缓存或 Tomcat 配置；不能把测试方式修正写成“应用性能优化”。

### 5.2 应用性能优化对比

本轮未做应用层优化，因此没有“优化前/后”对比；满足 NFR-04 要求的“至少一个核心接口优化前后对比，或说明未优化的实测依据”的后半项。当前观测下：

- 50/100 并发时 5 个目标接口 P90 均远低于目标值，未出现应用层慢查询/业务异常；没有证据支持为了本轮数字去降低 BCrypt cost 或放宽业务校验。
- 200 并发出现连接拒绝（4/5 场景），是后续优先调查方向（连接接受队列/线程池/操作系统连接资源），而不是通过降低线程数或修改测试断言掩盖。#53 后续已通过 `accept-count=100/300` 冷启动 A/B 验证（§9.3），只在命令行覆盖参数，未改变生产配置。

## 6. 复现步骤

1. 确保 main 为包含本轮修复的提交（历史复测基线为 `0b62f0a`），执行 `deploy/sql/001_schema.sql`、`002_seed.sql`（如数据库未初始化）并启动 MySQL 8.0.28 于 3308。
2. 构建后端（JDK 21）并启动于 18080（环境变量见 §2）；执行 `tests/performance/sql/prepare-data.sql`，核对应得 200 性能账号、201 商品、201 待支付会员单（含 9901/9999）。
3. 生成计划：`node tests/performance/scripts/generate-jmx.mjs`；确认 JMX 带 SyncTimer。
4. 在仓库根执行 JMeter：`-n -Jhost=localhost -Jport=18080 -Jthreads=<50|100|200> -JrampUp=1 -Jloops=10`（登录/下单/支付 `-Jloops=1`），每个消耗性场景前重跑 `prepare-data.sql`；输出到 `tests/performance/results/qa-02-20261230/*.jtl`。具体命令见 `tests/performance/README.md` §7。
5. 定向：`same-item-concurrent-order.jmx -Jthreads=100 -JrampUp=1 -JitemId=9901`；`payment-idempotency.jmx -Jthreads=100 -JrampUp=1 -JpayUser=perf_user_001 -JpayPassword=Campus@123 -JorderId=9999`；前后执行 `tests/performance/sql/verify.sql`。
6. 用 `tests/performance/scripts/summarize-jtl.mjs` 按目标 label 核对指标；需要重建 17 个场景的整套汇总时执行 `node tests/performance/scripts/summarize-qa02.mjs`。完整汇总与 `allThreads` 审计见 `tests/performance/results/qa-02-20261230/summary.json`、`allthreads-audit.json`；原始 JTL/日志/数据库 TSV 同目录保存。
7. #53 后续持续稳态：按 `tests/performance/README.md` §7.5 运行 `steady-login.jmx` / `steady-items.jmx`（`-Jthreads=50|100 -Jduration=60 -JrampUp=1`），结果保存到 `results/qa-02-followup-20261230/steady/`；用 `node tests/performance/scripts/summarize-qa02-followup.mjs` 生成该目录的 `summary.json`。
8. #53 后续 200 并发冷启动 A/B：先停止已有后端，设置 `JAVA_HOME`/`JMETER_HOME`/`CAMPUS_LOOP_DB_URL` 后运行 `tests/performance/scripts/run-cold-start-matrix.ps1 -AcceptCounts '100,300' -Runs 3 -Threads 200`；脚本每次启动全新 JVM、按参数覆盖 `--server.tomcat.accept-count`，结果见 `tests/performance/README.md` §7.6。

## 7. 证据清单

- 原始 JTL（17 个）：`tests/performance/results/qa-02-20261230/{login,items,orders,pay,analytics}-{50,100,200}.jtl`、`same-item-100.jtl`、`payment-100.jtl`；
- 每次执行的控制台/JMeter 日志与 `prepare-data.sql` 输出（同目录 `*.console.log`、`*.jmeter.log`、`prepare-*.log`；按仓库 `.gitignore` 的 `*.log` 规则仅本地保留，未提交，JTL 已足够复核指标）；
- 汇总：`tests/performance/results/qa-02-20261230/summary.json`（场景、样本、平均/P90/TPS/错误率/响应码/开始结束时间/判定）；
- 并发审计：`tests/performance/results/qa-02-20261230/allthreads-audit.json`（每个场景目标样本的 allThreads min/max/avg 及是否达到目标线程数）；
- 定向数据库核查：`same-item-before.tsv`、`same-item-after.tsv`、`payment-before.tsv`、`payment-after.tsv`；
- 历史 QA-04 低并发记录：`docs/test/QA-02_并发性能实测_2026-12-30.md` 及 `results/` 根目录旧文件（保留，不用于本轮结论）；
- 测试代码：`tests/performance/scripts/generate-jmx.mjs`、`tests/performance/scripts/summarize-qa02.mjs`、7 个 JMX、`tests/performance/README.md`。
- #53 后续证据：`tests/performance/results/qa-02-followup-20261230/` 下的 `summary.json`、`steady/*.jtl.gz`（4 个 60 秒稳态，gzip 压缩）、`cold-start/accept-{100,300}/run-{1,2,3}/login-200.jtl`（6 次冷启动 A/B）、每个冷启动运行目录的 `backend.out.txt`/`backend.err.txt`/`jmeter.out.txt` 与 `steady-resources.csv`；对应测试脚本为 `tests/performance/scripts/summarize-qa02-followup.mjs`、`run-cold-start-matrix.ps1`、`steady-login.jmx`、`steady-items.jmx`。`*.log` 本地辅助日志按 `.gitignore` 不提交；汇总脚本可直接读取 `.jtl.gz`。

## 8. 结论与待办

1. 主轮 17 个场景均真实执行并保存原始证据；50/100 并发共 10 个基线场景在单次突发窗口口径下达到 NFR-04 的平均响应、P90、TPS、错误率数值门槛，且 `allThreads` 证明达到 50/100 并发；主轮未做长时间稳态（见 §3.1），#53 后续已对登录/商品查询补充 60 秒稳态并通过（§9.4）。两个定向场景在真实 MySQL 上通过（1 单有效/99×409；支付 200:100 且只延期一次）。
2. 主轮 200 并发 4/5 场景出现连接拒绝或由其导致的 401，**200 并发稳定性未全部通过**，主轮根因尚未确认（疑似连接接受队列/资源限制）；#53 后续 A/B 支持默认 `accept-count=100` 接受队列不足为主要瓶颈（§9.3），但不把 50/100 的稳态结论外推为 200 全部接口通过。
3. 本轮对 JMX 的修改只修正测试触发方式和新增稳态计划，未做应用性能优化；#53 的参数对照也未修改生产配置，后续如需应用优化前后对比，应单独改动并用同口径重测。
4. Issue #13 已关闭；后续 Issue #53 的 PR #56 已由 neutral-jiang 于 2026-12-31T01:31:07Z 复审通过（APPROVED）并合并（merge commit `0592275`）；高泽本人复核签字已完成，Issue #53 已于 2026-12-31 关闭。是否扩大 200 并发/全接口稳态覆盖由责任人在后续任务中确认。

## 9. Issue #53 后续：200 并发根因验证与持续稳态（2026-12-30 晚）

### 9.1 背景与目标

Issue #13 主轮中，50/100 并发只验证了单次突发窗口，200 并发有 4/5 场景出现连接拒绝且根因未确认；Issue #53 作为 P1 后续，要求复现 200 并发连接拒绝并保存证据、评估 Tomcat/系统参数影响、增加持续稳态压测验证 TPS≥30，并如实记录边界。本轮不改产品代码、DDL、连接池或生产配置，只在测试分支增加稳态计划与复现脚本，并通过后端命令行参数做 A/B 实验。基线 main `e392742`（包含 PR #52 合并后的版本）；PR #56 提交时 base 已更新到 `1765a0f`，合并前因 #54 的 `docs/ai/QA-02.md` 文档合并更新为 `6b7ac87`；e392742→6b7ac87 之间只有 #54/#55 的测试/文档改动，不含生产代码，运行代码等价。

### 9.2 环境与参数

沿用 §2 的机器、JDK 21.0.13.1+2、Spring Boot 3.3.5 jar、MySQL 8.0.28（3308）、JMeter 5.6.3；后端端口 18080。仓库 `application.yml` 未显式配置 `server.tomcat.*` 或 `spring.datasource.hikari.*`，本轮未引入 Actuator，也没有 Tomcat/连接池内部计数器；只使用操作系统与 JVM 进程级资源采样。

- 后端启动参数（命令行覆盖，其他为默认值）：`--server.tomcat.accept-count=100`（或 300）、`--server.tomcat.max-connections=8192`、`--server.tomcat.threads.max=200`；Tomcat 默认接受队列长度为 100，Hikari 连接池未显式配置（默认 `maximumPoolSize=10`，本轮未独立测量其内部指标）。
- `steady-login.jmx`：50/100 线程，`-Jduration=60 -JrampUp=1`，CSV 账号循环登录；无集合点，调度器结束后停止。
- `steady-items.jmx`：50/100 线程，`-Jduration=60 -JrampUp=1`，循环 `GET /api/v1/items?page=1&pageSize=10`；无集合点。
- 冷启动 A/B：每次启动全新后端 JVM，健康检查通过后立即用 `login-baseline.jmx` 发起 200 线程、rampUp 1 秒的登录同步请求；同一 jar，仅 `server.tomcat.accept-count` 在 100 与 300 之间变化，各 3 次；不修改应用代码和数据库数据。

### 9.3 200 并发冷启动 A/B 结果

| accept-count | 轮次 | 样本数 | 错误样本/错误率 | 平均(ms) | P90(ms) | TPS | allThreads max | 结果 |
|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 100 | 1 | 200 | 20 / 10% | 4638.9 | 5156 | 38.75 | 200 | 连接拒绝 |
| 100 | 2 | 200 | 0 / 0% | 2017.9 | 2022 | 98.77 | 200 | 无连接拒绝 |
| 100 | 3 | 200 | 22 / 11% | 1484.8 | 1672 | 119.19 | 200 | 连接拒绝 |
| 300 | 1 | 200 | 0 / 0% | 1658.7 | 1663 | 120.05 | 200 | 无连接拒绝 |
| 300 | 2 | 200 | 0 / 0% | 5118.7 | 5124 | 39.01 | 200 | 无连接拒绝 |
| 300 | 3 | 200 | 0 / 0% | 1469.6 | 1474 | 135.5 | 200 | 无连接拒绝 |

- `accept-count=100`：3 次冷启动中 2 次出现连接拒绝（10%、11%），合计 42/600 失败样本；`accept-count=300`：3 次均无连接拒绝（0/600）。
- 失败均为 JMeter `Non HTTP response code: org.apache.http.conn.HttpHostConnectException`（`Connection refused`），发生在 HTTP 连接建立阶段；后端 stdout/stderr 未发现 `ERROR`/`Exception`/`Connection refused`/`accept` 关键词。主轮中下单/支付的 401 是登录准备请求先被连接拒绝的连带结果；本轮 A/B 只观察登录请求。
- 结论：**在本次单机、冷启动、200 线程同步登录的范围内，默认 `accept-count=100` 的接受队列不足是连接拒绝的主要瓶颈证据**（仅调整该参数即消除拒绝；失败不是接口返回业务错误）。每组 3 次、单接口、单机，样本量有限，不能排除 JVM JIT/线程启动/GC 与操作系统瞬时负载的放大作用；`accept-count=300` 的某次冷启动平均延迟仍达 5.12s，说明调大队列只解决了“能否连上”，200 并发冷启动延迟仍需另行优化。本轮没有修改生产配置。
- `cold-start/` 保存 6 个 `login-200.jtl` 以及每次的 `backend.out.txt`/`backend.err.txt`/`jmeter.out.txt`；失败样本未填 `allThreads` 时，`summary.json` 只统计有限值并如实给出最大值。
- 证据来源：这 6 次冷启动 A/B 由早期本地辅助脚本 `local-backend\cold-start-matrix.ps1`（未纳入仓库）执行；各次 `jmeter.out.txt`（UTF-16LE）记录了该脚本路径，证据目录中没有 `cold-start-manifest.json`。仓库内 `run-cold-start-matrix.ps1` 用于固化复现，仅做过 1 次 `accept-count=100` 冒烟（输出未入库）；重跑仓库脚本会生成 manifest，现有 6 次证据不能视为由仓库脚本直接产出。

### 9.4 持续 60 秒稳态结果（50/100 并发，默认 accept-count=100）

| 场景 | 线程 | 实际时长(s) | 样本数 | allThreads min/max | 平均(ms) | P90(ms) | TPS | 错误率 | 判定 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| steady-login-50 | 50 | 59.98 | 22214 | 1 / 50 | 133.7 | 191 | 370.34 | 0% | 通过 |
| steady-login-100 | 100 | 60.01 | 22608 | 1 / 100 | 262.9 | 422 | 376.73 | 0% | 通过 |
| steady-items-50 | 50 | 59.97 | 126575 | 5 / 50 | 23.4 | 25 | 2110.71 | 0% | 通过 |
| steady-items-100 | 100 | 59.99 | 129909 | 3 / 100 | 45.8 | 48 | 2165.4 | 0% | 通过 |

- 对照 NFR-04：50 并发平均≤1500ms、P90≤2000ms、TPS≥30、错误率≤1%；100 并发平均≤2500ms、P90≤3000ms、TPS≥30、错误率≤2%。4 个场景全部达到门槛；`allThreads` 证明目标活动线程数达到 50/100。
- 登录持续 TPS 约 370–377，高于主轮单次突发登录的 226.24/258.40（口径不同：主轮为同步请求短窗口，本续测为 60 秒调度窗口）；商品列表查询持续 TPS 约 2111–2165。两者均证明 60 秒窗口内持续 TPS≥30，但 1 分钟压测不代表长时间稳定性；BCrypt 登录仍是 CPU 成本较高的路径。
- `steady-resources.csv` 覆盖 19:06:56–19:12:58 共 110 个采样（约 4 秒间隔）：系统 CPU 11%–100%（平均 58.5%），Java 进程 CPU 时间增量 3747s，Java WorkingSet 247.6–452.6MB（平均 349MB），JVM 线程数 74–171。采样为进程级粗粒度，不包含 Tomcat 内部线程池/队列计数或 Hikari 连接池活动，不能据此定量连接池瓶颈；CPU 在某些登录稳态采样点达到 100%，提示登录 CPU/BCrypt 与 JIT 可能是延迟成本而非连接池的主因，需后续更细粒度 profiling。
- 边界：本轮只对登录与商品查询做了 60 秒稳态；订单创建、会员支付、运营统计以及 200 并发下的 60 秒稳态未做；登录稳态使用 CSV 的 `perf_user_*` 账号（不需要 SQL 写入），商品查询/登录均不执行 `prepare-data.sql` 之外的状态修改。NFR-04 的“至少一个核心接口优化前后对比或说明未优化依据”仍按 §5.2 记录为未改应用代码，只有参数对照。

### 9.5 结论、限制与后续

1. **200 并发根因（支持性证据）**：默认 `accept-count=100` 的接受队列不足是本次 200 并发冷启动连接拒绝的主要瓶颈证据；将命令行 `accept-count` 放宽到 300 后三次冷启动均无连接拒绝。该结论仅适用于当前单机、该 jar、该操作系统与 200 线程冷启动登录场景，不代表所有接口在 200 并发下都稳定；它是 6 次冷启动 A/B 的支持性实验证据，不是唯一根因的穷尽证明，也不能直接作为生产调参结论。
2. **持续稳态**：登录和公开商品列表在 50/100 并发持续 60 秒下均满足 NFR-04 数值门槛，持续 TPS 远超 30；其他接口未做同口径 60 秒稳态，不能外推。
3. **未做生产优化**：未修改应用代码、索引、连接池或生产配置；A/B 仅为问题验证，若后续要调整参数，应作为独立改动记录前后对比、资源与安全权衡并验证 200 并发延迟。
4. **后续建议**：如需覆盖下单/支付/运营统计的持续稳态和 200 并发稳定性，建议在 Issue #53 或新优化任务中补测；若生产预期 200 并发冷启动，需评估接受队列/线程池/连接池与冷启动延迟，当前不把“调大 accept-count”直接作为生产变更结论。

### 9.6 复现命令

在仓库根执行（`$jm` 为 `%JMETER_HOME%\bin\jmeter.bat`；PowerShell 下带点参数要整体引用，避免被拆成多个参数）：

```powershell
$jm = "$env:JMETER_HOME\bin\jmeter.bat"
# 60 秒持续稳态（示例：50 并发登录；100 并发改为 -Jthreads=100）
& $jm -n '-Jhost=localhost' -Jport=18080 -t tests/performance/steady-login.jmx `
  -Jthreads=50 -Jduration=60 -JrampUp=1 '-JdataFile=tests/performance/data/test-data.csv' `
  -l tests/performance/results/qa-02-followup-20261230/steady/steady-login-50.jtl

# 商品查询稳态
& $jm -n '-Jhost=localhost' -Jport=18080 -t tests/performance/steady-items.jmx `
  -Jthreads=50 -Jduration=60 -JrampUp=1 `
  -l tests/performance/results/qa-02-followup-20261230/steady/steady-items-50.jtl

# 重建 follow-up 汇总（支持 .jtl 或 .jtl.gz）
node tests/performance/scripts/summarize-qa02-followup.mjs
```

冷启动 A/B（脚本每次启动全新 JVM；先停止 18080 上已运行的后端）：

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
$env:JMETER_HOME = 'C:\path\to\apache-jmeter-5.6.3'
$env:CAMPUS_LOOP_DB_URL = 'jdbc:mysql://127.0.0.1:3308/campus_loop?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false'
.\tests\performance\scripts\run-cold-start-matrix.ps1 -AcceptCounts '100,300' -Runs 3 -Threads 200
```

完整后端启动参数、数据准备与 7 个主轮计划的命令见 §6 和 `tests/performance/README.md`；A/B 的 6 个 JTL 与每次启动日志见 `tests/performance/results/qa-02-followup-20261230/cold-start/`。`steady/` 下的 JTL 在验证后以 gzip 保存为 `.jtl.gz`，`summarize-qa02-followup.mjs` 会优先读取 `.jtl`，不存在时解压 `.jtl.gz`。

### 9.7 证据清单

- 汇总：`tests/performance/results/qa-02-followup-20261230/summary.json`（稳态 4 场景、冷启动 6 次、资源统计与根因实验结论）。
- 稳态：`tests/performance/results/qa-02-followup-20261230/steady/steady-login-{50,100}.jtl.gz`、`steady-items-{50,100}.jtl.gz`（原始 JTL 的 gzip 副本，已校验解压一致）及本地 `.log`（按 `.gitignore` 不提交）。
- 冷启动 A/B：`tests/performance/results/qa-02-followup-20261230/cold-start/accept-{100,300}/run-{1,2,3}/login-200.jtl`，每个目录附带 `backend.out.txt`、`backend.err.txt`、`jmeter.out.txt`；这 6 次由早期本地辅助脚本 `local-backend\cold-start-matrix.ps1` 执行（未入库，目录无 manifest），仓库 `run-cold-start-matrix.ps1` 仅用于固化复现。
- 资源：`tests/performance/results/qa-02-followup-20261230/steady-resources.csv`（时间戳、系统 CPU、Java CPU 秒、WorkingSet MB、JVM 线程数）。
- 脚本：`tests/performance/scripts/summarize-qa02-followup.mjs`、`tests/performance/scripts/run-cold-start-matrix.ps1`、`tests/performance/scripts/generate-jmx.mjs`、`steady-login.jmx`、`steady-items.jmx`。
- 本轮结果与基线、AI 记录的关系：主轮 JTL/汇总仍在 `tests/performance/results/qa-02-20261230/`；#53 后续只追加 `qa-02-followup-20261230/`，不覆盖主轮或 QA-04 证据。AI 使用记录更新见 `docs/ai/QA-02_后续_2026-12-30.md`（主轮 `docs/ai/QA-02.md` 的合入/评审状态由 PR #54 单独维护）。
