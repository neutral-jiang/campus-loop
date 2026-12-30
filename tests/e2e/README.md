# Campus Loop Selenium E2E

本目录是 Issue #12 / #42 的可重复浏览器端到端测试。测试只操作真实 Vite 前端、Spring Boot 后端与 MySQL，不拦截或 Mock 接口。

## 1. 前置条件

- 已启动前端（默认 `http://127.0.0.1:5173`）与后端（默认 `http://127.0.0.1:8080`），后端连接**测试专用 MySQL 数据库**。
- 本机已安装 Microsoft Edge；Selenium 4.55 可通过 Selenium Manager 匹配驱动，也可预先设置 `SE_CACHE_PATH` 缓存驱动。脚本在 Windows 上默认显式使用 `C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe`，可用 `CAMPUS_E2E_EDGE_BINARY` 覆盖。
- Python 3.12+（本次实跑 3.12.14）。安装依赖：

```powershell
python -m pip install -r tests/e2e/requirements.txt
```

仓库 SQL 使用 MySQL 8 语法并固定库名 `campus_loop`。本次本机验证使用独立库 `campus_loop_bverify`（仅导入临时 SQL 时将库名、排序规则和种子 UPSERT 适配到本机 MySQL 5.7，未改仓库 SQL）。复现时请使用独立测试库或独立 MySQL 实例，不要复用共享开发库。

## 2. 完整主流程（推荐，#12 / #42）

`test_full_flow.py` 从干净种子库开始，用**两个全新注册账号**（买家、商家）和两个同时打开的 Edge 会话，完整执行：

注册登录 → 双方购买会员/模拟支付 → 商家发布两张 PNG + 富文本商品 → 买家搜索并查看详情 → 买家发起站内信、商家回复、买家轮询收到 → 买家真实下单 → 商家确认 → 买家确认完成 → 买家评价 → 商家信誉更新 → 管理员角色守卫 → API 与 MySQL 终态核对。

它**不使用 SQL 已完成订单夹具**，也不读取种子商品 2 作为订单来源。

```powershell
$env:CAMPUS_E2E_DB_PASSWORD = "<测试库密码>"
python -X utf8 tests/e2e/test_full_flow.py `
  --base-url http://127.0.0.1:5173 `
  --backend-url http://127.0.0.1:8080 `
  --output-dir docs/test/evidence/e2e `
  --mysql "<mysql.exe 路径>" `
  --db-port 3306 --db-user root --db-name campus_loop_bverify `
  --git-head (git rev-parse HEAD)
```

运行要求：隔离库为**刚初始化的干净种子状态**；每次运行会注册唯一新账号（`e2e_fb_*` / `e2e_fm_*`）并新建商品/订单，无需手工准备夹具。`--headed` 显示浏览器，`--timeout 20` 可调整显式等待，数据库参数也可用 `CAMPUS_E2E_DB_*` 环境变量传入。

正式结果：[docs/test/e2e.md](../../docs/test/e2e.md)；证据：[docs/test/evidence/e2e/full-1230-165328-1f2f/](../../docs/test/evidence/e2e/full-1230-165328-1f2f/)。退出码 `0` 表示完整主流程 PASS，`1` 表示失败；失败时会在输出目录生成 `full-e2e-result.json` 和失败截图。

## 3. B 域组件回归（可选）

`test_campus_loop.py` 保留 B 域可重复组件回归：注册/登录、会员、商品发布/编辑、公开搜索/详情、评价入口/提交/信誉展示、角色守卫。

```powershell
python -X utf8 tests/e2e/test_campus_loop.py `
  --base-url http://127.0.0.1:5173 --backend-url http://127.0.0.1:8080 `
  --output-dir docs/test/evidence/e2e `
  --mysql "<mysql.exe 路径>" --db-port 3306 --db-user root --db-name campus_loop_bverify `
  --allow-db-fixtures
```

注意：该脚本的 `BUYER-REVIEW` 仍使用 `--allow-db-fixtures` 的已完成订单 SQL 夹具（`id=9100`），仅用于隔离验证 B 域评价逻辑，**不是完整主流程证据**。脚本拒绝在库名不含 `e2e`/`verify` 的数据库执行该夹具。

## 4. C 域专项测试

- `test_order_flow.py`：种子商品 2 下单→商家确认→买家完成→运营指标；要求种子库商品 2 为 `ON_SALE`。结果见 [C-02_订单主链路E2E_2026-12-30.md](../../docs/test/C-02_订单主链路E2E_2026-12-30.md)。
- `test_chat_flow.py`：两个独立 Edge 会话的站内信问答、轮询、API/MySQL 核对；使用种子账号与种子商品 2。结果见 [C-01_站内信E2E_2026-12-30.md](../../docs/test/C-01_站内信E2E_2026-12-30.md)。
- `test_chat_concurrency_mysql.py`：真实 MySQL REPEATABLE-READ 并发会话回归（5 轮 × 8 并发）。结果见 [C-01_站内信并发回归_2026-12-30.md](../../docs/test/C-01_站内信并发回归_2026-12-30.md)。

专项脚本默认端口/库名可按本机环境用参数覆盖；正式结果以对应文档为准。

## 5. 结果与证据边界

- 输出目录为 `--output-dir/full-<runId>/`，含 `full-e2e-result.json` 和 `screenshots/`；JSON 记录代码版本、环境、19 个步骤、API/MySQL 核对结果和截图列表。
- `test_campus_loop.py` 的 `browserConsoleSevere` 只记录应用来源的 SEVERE 日志；Edge 自身 MSN 后台页的 CSP/unload 日志单独计数，不视为应用错误。
- 完整主流程通过后，是否关闭 Issue #12/#42 仍需责任人复核、PR 评审与合入确认；测试报告不把未执行的异常/并发分支写成已由 Selenium 覆盖。
