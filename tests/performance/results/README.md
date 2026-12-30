# QA-02 性能结果文件说明

- `*.jtl`：JMeter 原始样本，按 JMeter 标准 CSV 字段；本目录共 17 个场景。
- `summary.json`：`summarize-jtl.mjs` 汇总的样本数、平均、P90、TPS、错误和响应码；UTF-8（已去除 BOM）。其中不含 `allThreads`。
- `allthreads-audit.json`：独立解析 17 个 JTL 目标 label 的 `allThreads`，记录每个场景的样本数、最大/平均有效并发。15 个 50/100/200 线程参数基线最大有效并发仅 1–2；两个定向场景最大 100。
- `*-before.tsv` / `*-after.tsv`：定向场景的 MySQL 前后查询，原由 MySQL 客户端输出为 UTF-16LE、无统一表头，按首列 marker 解释：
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
- 15 个基线场景没有独立 MySQL before/after TSV；只有上述两个定向场景有数据库前后核对。

注：JTL 的 `allThreads` 是 JMeter 线程活动数，用于判断是否形成目标并发；它不是服务端同时在处理的请求数。
