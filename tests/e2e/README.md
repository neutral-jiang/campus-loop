# Campus Loop Selenium E2E

本目录是 Issue #12 的可重复浏览器端到端测试。测试只操作真实 Vite 前端、Spring Boot 后端与 MySQL，不拦截或 Mock 接口。

## 1. 前置条件

- 已启动前端（默认 `http://127.0.0.1:5173`）与后端（默认 `http://127.0.0.1:8080`），后端连接**测试专用 MySQL 数据库**。
- 本机已安装 Microsoft Edge；Selenium 4.55 通过 Selenium Manager 自动匹配驱动，也可预先设置 `SE_CACHE_PATH` 缓存驱动。
- Python 3.12+（本次实跑 3.12.14）。安装依赖：

```powershell
python -m pip install -r tests/e2e/requirements.txt
```

仓库 SQL 使用 MySQL 8 语法并固定库名 `campus_loop`。本次本机验证使用独立库 `campus_loop_bverify`（仅导入临时 SQL 时将库名、排序规则和种子 UPSERT 适配到本机 MySQL 5.7，未改仓库 SQL）。复现时请使用独立测试库或独立 MySQL 实例，不要复用共享开发库。

## 2. 运行

```powershell
$env:CAMPUS_E2E_DB_PASSWORD = "<测试库密码>"
python -X utf8 tests/e2e/test_campus_loop.py `
  --base-url http://127.0.0.1:5173 `
  --backend-url http://127.0.0.1:8080 `
  --output-dir docs/test/evidence/e2e `
  --mysql "<mysql.exe 路径>" `
  --db-port 3306 --db-user root --db-name campus_loop_bverify `
  --allow-db-fixtures
```

其他参数：`--headed` 显示浏览器；`--timeout 15` 调整显式等待；数据库参数可用 `CAMPUS_E2E_DB_*` 环境变量传入。

### C-02 订单主链路专项

`test_order_flow.py` 独立覆盖订单下单→商家确认→买家完成→运营指标，使用种子商品 2（`merchant_demo` 发布、`student_demo` 有效会员）真实窗口和真实 API，不使用 SQL 已完成订单夹具。要求数据库为干净种子状态（商品 2 为 ON_SALE）：

```powershell
python -X utf8 tests/e2e/test_order_flow.py `
  --base-url http://127.0.0.1:5174 `
  --backend-url http://127.0.0.1:18080 `
  --output-dir docs/test/evidence/e2e `
  --mysql "<mysql.exe 路径>" --db-port 3308 --db-name campus_loop
```

本次结果见 [docs/test/C-02_订单主链路E2E_2026-12-30.md](../../docs/test/C-02_订单主链路E2E_2026-12-30.md)。

### C-01 站内信专项

`test_chat_flow.py` 创建两个独立 Edge 会话（买家、商家同时在线），覆盖商品详情咨询入口、站内信列表、发消息、商家回复、买家 3 秒轮询收消息、API 未读和 MySQL 核对。使用种子商品 2，要求数据库为干净种子状态；聊天不要求会员：

```powershell
python -X utf8 tests/e2e/test_chat_flow.py `
  --base-url http://127.0.0.1:5174 `
  --backend-url http://127.0.0.1:18080 `
  --output-dir docs/test/evidence/e2e `
  --mysql "<mysql.exe 路径>" --db-port 3308 --db-name campus_loop
```

本次结果见 [docs/test/C-01_站内信E2E_2026-12-30.md](../../docs/test/C-01_站内信E2E_2026-12-30.md)。

真实 MySQL REPEATABLE-READ 并发会话回归（5 轮 × 8 并发，每轮一个新买家）：

```powershell
python -X utf8 tests/e2e/test_chat_concurrency_mysql.py `
  --backend-url http://127.0.0.1:18080 `
  --mysql "<mysql.exe 路径>" --db-port 3308 --db-name campus_loop `
  --output-dir docs/test/evidence/chat-rr
```

结果：5 轮均 8×200、同一会话 ID、数据库该买家+商品 1 行。证据见 [docs/test/C-01_站内信并发回归_2026-12-30.md](../../docs/test/C-01_站内信并发回归_2026-12-30.md)。

## 3. 数据库夹具与安全边界

- `BUYER-REVIEW` 用例需要一笔真实 `COMPLETED` 订单，但 C 域 #9 尚未提供下单/完成接口。脚本会先删除测试订单 `id=9100` 及其评价，再插入订单 `9100`（买家 `student_demo`、商家 `merchant_demo`、商品“宿舍小台灯”，`COMPLETED`）。**这是明确标注的夹具，不代表下单流程通过。**
- 仅当显式传入 `--allow-db-fixtures` 且库名包含 `e2e` 或 `verify` 时才会执行该夹具。仍请确保该库只用于测试。
- 其余用例通过页面真实注册新账号（`e2e_u_*`、`e2e_m_*`）并操作真实接口；不会向共享库写入这些账号，除非误将共享库命名成上述形式。
- 上传图片夹具为 `fixtures/e2e-cover-1.png`、`fixtures/e2e-cover-2.png`；后端应把上传文件存到外部目录，不应进 Git。

## 4. 结果与退出码

- 输出目录为 `--output-dir/<runId>/`，含 `e2e-result.json`、`console.log`、成功/失败截图。
- 退出码：`0` 全部通过；`1` 存在失败用例；`2` 已执行用例无失败，但完整主流程被 C 域 #8/#9 阻塞（`PARTIAL`）；`3` 启动脚本/浏览器异常。
- `browserConsoleSevere` 只记录应用来源的 SEVERE 日志；Edge 自身 MSN 后台页的 CSP/unload 日志单独计数到 `browserConsoleIgnoredEdgeNoise`，不视为应用错误。
- `PARTIAL` 时 **不能关闭 Issue #12**，也不能把本报告写成“完整主交易流程通过”。待 C 域接口合入后，需要补真实站内信、下单锁单、确认、完成到评价的浏览器链路。

本次正式结果与证据见 [docs/test/e2e.md](../../docs/test/e2e.md) 和 `docs/test/evidence/e2e/`。
