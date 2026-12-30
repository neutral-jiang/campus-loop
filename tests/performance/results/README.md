# QA-02 性能结果文件说明

本目录包含两轮证据，不能混用：

- **根目录文件：** 2026-12-30 早先 QA-04 的首轮记录（15 个基线 + 2 个定向场景）。当时 15 个基线的 JMX 使用 rampUp 10/20/40s 且每线程只发一次请求，`allthreads-audit.json` 记录 15 个基线最大有效并发仅 1–2；该轮已由 QA-04 记录说明“持续 TPS 未证明”，**不能用于证明 50/100/200 并发**。
- **`qa-02-20261230/`：** 2026-12-30 15:47 修复 JMX 触发方式（SyncTimer 集合点 + `-JrampUp=1`）后的 QA-02 复测记录，`docs/test/performance.md` 的结论以该目录为准。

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
