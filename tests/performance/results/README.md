# QA-02 性能结果文件说明

本目录包含三轮证据，不能混用：

- **根目录文件：** 2026-12-30 早先 QA-04 的首轮记录（15 个基线 + 2 个定向场景）。当时 15 个基线的 JMX 使用 rampUp 10/20/40s 且每线程只发一次请求，`allthreads-audit.json` 记录 15 个基线最大有效并发仅 1–2；该轮已由 QA-04 记录说明“持续 TPS 未证明”，**不能用于证明 50/100/200 并发**。
- **`qa-02-20261230/`：** 2026-12-30 15:47 修复 JMX 触发方式（SyncTimer 集合点 + `-JrampUp=1`）后的 QA-02 主轮复测记录，对应 Issue #13；`docs/test/performance.md` §1–§8 以该目录为准。
- **`qa-02-followup-20261230/`：** 2026-12-30 晚 Issue #53 后续：4 个 60 秒稳态场景（登录/商品查询 × 50/100）与 6 次 200 并发冷启动 `accept-count` A/B，`docs/test/performance.md` §9 以该目录为准。

## `qa-02-20261230/` 内容

- `*.jtl`：JMeter 原始样本，共 17 个场景（15 个基线：login/items/orders/pay/analytics × 50/100/200；2 个定向：same-item-100、payment-100），按 JMeter 标准 CSV 字段；
- `*.console.log`、`*.jmeter.log`、`prepare-*.log`：各场景 JMeter 控制台/JMeter 日志与运行前 `prepare-data.sql` 执行输出；
- `summary.json`：`tests/performance/scripts/summarize-qa02.mjs` 汇总的样本数、平均、P90、TPS、错误率和响应码，UTF-8；含 `allThreads` 最小/最大/平均及每场景判定；
- `allthreads-audit.json`：独立审计 17 个场景目标 label 的 `allThreads` 最大值与是否达到预期线程数（`reachedExpectedConcurrency`）。50/100 基线以及一般 200 场景成功样本达到 50/100/200；支付 200 因 73 个连接失败样本缺少 `allThreads`，观测最大值为 159，已如实记录；
- `same-item-before.tsv` / `same-item-after.tsv`、`payment-before.tsv` / `payment-after.tsv`：两个定向场景的 MySQL 前后查询，由 MySQL 客户端输出为 UTF-16LE、无统一表头，按首列 marker 解释：
  - `PRE`：`marker, membership_order_id, status, valid_until, paid_at`；
  - `PRE_PAID`：`marker, membership_order_id, valid_until`；
  - `POST`：`marker, membership_order_id, status, valid_until, paid_at`；
  - `POST_PAID`：`marker, membership_order_id, valid_until`；
  - `COUNT`：`marker, paid_order_count, user_count, paid_amount`；
  - `BEFORE`：`marker, item_id, status, price`；
  - `BEFORE_COUNT`：`marker, order_count`；
  - `AFTER`：`marker, item_id, status`；
  - `AFTER_COUNT`：`marker, order_count, valid_order_count`；
  - `AFTER_ROWS`：`marker, order_id, status, item_id, price`。
- 15 个基线场景没有独立 MySQL before/after TSV；只有上述两个定向场景有数据库前后核对。JMeter HTML 报告本轮未生成，可用原始 JTL 和 `summary.json` 复核。

注：JTL 的 `allThreads` 是 JMeter 线程活动数，用于判断是否形成目标并发；它不是服务端同时在处理的请求数的独立测量。P90/TPS 等完整口径与结论见 `docs/test/performance.md`。

## `qa-02-followup-20261230/` 内容（Issue #53）

- `summary.json`：`tests/performance/scripts/summarize-qa02-followup.mjs` 生成的后续汇总，含 4 个稳态场景、6 次冷启动 A/B 与资源采样统计；路径优先指向 `.jtl.gz` 或冷启动 `.jtl`。
- `steady/steady-login-{50,100}.jtl.gz`、`steady-items-{50,100}.jtl.gz`：60 秒稳态原始 JTL 的 gzip 压缩副本，解压后与运行产物字节一致；`steady-*-jmeter.log` 为本地日志，按 `.gitignore` 不提交。稳态使用默认 Tomcat 配置（`accept-count=100`），登录与商品查询各覆盖 50/100 并发。
- `steady-resources.csv`：同一批稳态运行的进程级采样（时间戳、系统 CPU%、Java 进程 CPU 秒、WorkingSet MB、JVM 线程数），约 4 秒采样间隔；不是 Tomcat/Hikari 内部指标。
- `cold-start/accept-{100,300}/run-{1,2,3}/`：每次全新 JVM 启动后的 200 线程/rampUp=1 登录 JTL，以及 `backend.out.txt`、`backend.err.txt`、`jmeter.out.txt`、本地 `jmeter.log`（不提交）。同一 jar 仅命令行覆盖 `server.tomcat.accept-count`，其余 `max-connections=8192`、`threads.max=200` 固定。
- 结果：后续 4 个 60 秒稳态场景均达到 NFR-04 数值门槛（登录 50/100 TPS 约 370/377，商品 50/100 TPS 约 2111/2165）；`accept-count=100` 冷启动 3 次中 2 次连接拒绝，`accept-count=300` 3 次均无连接拒绝，但冷启动延迟仍可达 5.12s。边界与结论见 `docs/test/performance.md` §9。
- 证据来源：上述 6 次冷启动 A/B 由早期本地辅助脚本 `local-backend\cold-start-matrix.ps1`（未入库）执行；各次 `jmeter.out.txt`（UTF-16LE）记录了该路径，本目录没有 `cold-start-manifest.json`。仓库内 `run-cold-start-matrix.ps1` 是固化复现脚本，2026-12-30 仅冒烟 1 次（临时输出已删）；重跑会生成 manifest，但现有证据不能视为由仓库脚本直接产出。
- 口径：报告与 `summary.json` 记录的基线为 `e392742`；PR 当前 base `1765a0f` 仅多 #55 的 QA-01 测试/文档改动，不含生产代码，运行代码等价。
- 该目录不包含数据库 TSV；Issue #53 的后续稳态只读登录/商品查询，200 冷启动 A/B 只观察登录；主轮定向场景的数据库前后核对仍以 `qa-02-20261230/` 为准。
