# QA-01 / Issue #12 Selenium 端到端测试记录（含 #42 真实订单→评价）

- **执行日期：** 2026-12-30（Asia/Shanghai）
- **负责人/执行人：** 范雪涵（`noctis5258`）；本轮由 AI 编码代理在本机实际执行，责任人仍需复核并提交 PR 评审。
- **被测代码版本：** `main` `ccec732831f072c2fcf652f69b9c1c7c09d66835`（已含 #8 站内信、#9 订单/前端、#37 评价；以及 #43/#45/#47 等合并）。
- **结论：** **完整主流程 PASS**，19 个步骤、16 张截图；无 SQL 已完成订单夹具、无接口 Mock。真实完成“注册登录 → 会员模拟支付 → 发布多图/富文本 → 搜索详情 → 站内信 → 真实下单 → 商家确认 → 买家完成 → 评价 → 信誉更新”，并核对 API 与 MySQL 终态。
- **当前主证据：** [full-e2e-result.json](evidence/e2e/full-1230-165328-1f2f/full-e2e-result.json)
- **历史局部证据：** `evidence/e2e/101720a8/` 是 #8/#9 合入前的 B 域局部验证（评价使用明确标注的已完成订单夹具）；保留作历史对照，**不再作为 #12 完整主流程的验收依据**。

## 1. 环境与运行方式

| 项目 | 实际值 |
|---|---|
| 操作系统 | Windows |
| 浏览器 | Microsoft Edge 159.0.4402.78，headless，Selenium 4.55.0 |
| Python | 3.12.14 |
| 前端 | Vite 开发服务 `http://127.0.0.1:5173`，Node v26.15.1 |
| 后端 | 最新 main 构建的 Spring Boot JAR，`http://127.0.0.1:8080`，JDK 21 |
| 数据库 | 独立隔离库 `campus_loop_bverify`，MySQL 5.7.26（`127.0.0.1:3306`） |
| 数据库来源 | 空库导入 `deploy/sql/001_schema.sql` + `002_seed.sql`；仅为兼容本机 MySQL 5.7，临时将排序规则/种子 UPSERT 适配为可执行语法，未修改仓库 SQL |
| 上传目录 | 工作区外置目录，未写入仓库/Git |
| 结果时间 | 2026-12-30 16:54:11（Asia/Shanghai，JSON `executedAt`） |

脚本与复现说明见 [tests/e2e/README.md](../../tests/e2e/README.md)。完整主流程运行命令要点：

```powershell
python -X utf8 tests/e2e/test_full_flow.py `
  --base-url http://127.0.0.1:5173 --backend-url http://127.0.0.1:8080 `
  --output-dir docs/test/evidence/e2e `
  --mysql "<mysql.exe>" --db-name campus_loop_bverify --db-port 3306 --db-user root `
  --git-head ccec732
```

`test_full_flow.py` 从干净种子库开始，通过页面真实注册两个唯一新账号（买家与商家），没有 `--allow-db-fixtures` 开关，不插入任何测试订单。

## 2. 完整主流程结果（19 步，PASS）

| 阶段 | 实际动作与断言 |
|---|---|
| 环境 | `/api/v1/health` 返回后端/数据库 `UP` |
| 买家会员 | 真实 `/register` 注册新普通用户 → `/login` 登录 → `/membership` 显示“模拟支付/未开通” → 创建会员订单 → 模拟支付成功 → 显示“有效会员” |
| 商家会员 | 真实注册新商家并登录 → 同流程购买会员并模拟支付成功 → 显示“有效会员” |
| 商品发布 | 商家 `/my/items` → 发布表单 → 分类“图书教材” → 标题/摘要/价格 `66.60`/富文本描述 → 真实上传两张 PNG → 提交发布 → “我的商品”显示在售 |
| 搜索与详情 | 买家 `/items` 输入唯一关键词搜索 → 命中商品卡片 → 进入 `/items/4` → 校验标题、`¥66.60`、分类、两张可加载图片、富文本 `<b>` 渲染 |
| 站内信 | 买家从详情点击“咨询卖家” → `/messages/2` → 发送消息；商家在另一浏览器打开 `/messages` → 从会话列表进入 → 回复；买家页面**不刷新**，轮询收到商家回复 |
| 真实下单 | 买家回到商品详情点击“立即下单” → 进入 `/orders/4` → 显示“待商家确认” → 捕获订单号 `ORD20261230165356C84CE1F28C6F` |
| 商家确认 | 商家 `/orders` 使用订单号定位记录 → 点击“确认订单” → 确认弹窗 → 显示“已确认，待线下完成” |
| 买家完成 | 买家重新打开 `/orders/4` → 点击“确认完成” → 确认弹窗 → 显示“已完成” |
| 真实评价 | 买家点击“去评价” → `/my/reviews` 对真实已完成订单点击“去评价” → 选择 5 星、填写文字评价 → 提交成功 |
| 信誉展示 | 点击“查看商家信誉” → `/sellers/6` 显示新评价内容、买家昵称、`1 条评价`、均分 `5.0`；返回 `/my/reviews` 显示“已评价” |
| 管理员角色 | 第三个浏览器会话以 `admin` 登录 → `/admin/users` 显示“用户与商家管理”；访问 `/orders` 被路由守卫重定向 `/403` |
| API 核对 | 买家/商家订单详情均为 `COMPLETED`；评价入口 `reviewed=true` 且返回 `reviewId=2`；商家信誉 `reviewCount=1, averageRating=5.0`；商品评价分页 `total=1` 且含 `buyerNickname` |
| MySQL 核对 | 订单 `status=COMPLETED` 且 `completed_at=2026-12-30 16:54:00`；商品 `status=SOLD`；评价恰 1 条、5 星、内容一致；会话 1 条、消息 2 条、未读 0；买卖双方各有 1 笔已支付会员订单 |

### 本轮测试数据（来自 JSON）

| 对象 | 本轮值 |
|---|---|
| 被测账号 | 买家 `e2e_fb_5c3360`（id=5，昵称“全流程买家-5c3360”）；商家 `e2e_fm_5c3360`（id=6，昵称“全流程商家-5c3360”） |
| 商品 | id=4，标题“全流程闲置教材 5c3360”，价格 66.60 |
| 订单 | id=4，订单号 `ORD20261230165356C84CE1F28C6F` |
| 会话 | id=2，消息 2 条，未读 0 |
| 评价 | id=2，rating=5，text=“全流程真实订单评价：物品与描述一致 5c3360” |

## 3. 截图证据

截图均由本轮真实浏览器在关键断言后生成，位于 [evidence/e2e/full-1230-165328-1f2f/screenshots/](evidence/e2e/full-1230-165328-1f2f/screenshots/)：

- [01 买家会员有效](evidence/e2e/full-1230-165328-1f2f/screenshots/01-buyer-membership-active.png)
- [02 商家会员有效](evidence/e2e/full-1230-165328-1f2f/screenshots/02-merchant-membership-active.png)
- [03 商家发布商品成功](evidence/e2e/full-1230-165328-1f2f/screenshots/03-merchant-item-published.png)
- [04 公开商品详情（两图/富文本）](evidence/e2e/full-1230-165328-1f2f/screenshots/04-public-item-detail.png)
- [05 买家发起会话并发送消息](evidence/e2e/full-1230-165328-1f2f/screenshots/05-buyer-chat-sent.png)
- [06 商家打开会话](evidence/e2e/full-1230-165328-1f2f/screenshots/06-merchant-chat-opened.png)
- [07 买家轮询收到商家回复](evidence/e2e/full-1230-165328-1f2f/screenshots/07-buyer-polling-received.png)
- [08 下单前商品详情](evidence/e2e/full-1230-165328-1f2f/screenshots/08-item-before-order.png)
- [09 真实下单待商家确认](evidence/e2e/full-1230-165328-1f2f/screenshots/09-order-created-pending.png)
- [10 商家确认订单](evidence/e2e/full-1230-165328-1f2f/screenshots/10-merchant-confirmed.png)
- [11 买家确认完成](evidence/e2e/full-1230-165328-1f2f/screenshots/11-buyer-completed.png)
- [12 买家评价提交成功](evidence/e2e/full-1230-165328-1f2f/screenshots/12-buyer-review-submitted.png)
- [13 商家信誉与真实评价更新](evidence/e2e/full-1230-165328-1f2f/screenshots/13-seller-reputation-updated.png)
- [14 买家评价入口已评价](evidence/e2e/full-1230-165328-1f2f/screenshots/14-my-reviews-reviewed.png)
- [15 管理员用户管理页](evidence/e2e/full-1230-165328-1f2f/screenshots/15-admin-users.png)
- [16 管理员访问订单页被拒绝](evidence/e2e/full-1230-165328-1f2f/screenshots/16-admin-role-guard.png)

## 4. 历史测试与专项测试

- `test_campus_loop.py`：B 域组件回归（注册、会员、发布/编辑、搜索详情、评价入口、角色守卫）。其中 `BUYER-REVIEW` 仍保留 `--allow-db-fixtures` 的 SQL 已完成订单夹具；该夹具仅用于隔离验证 B 域评价逻辑，不能替代本节完整主流程证据。
- `test_chat_flow.py`：#8 双会话站内信专项（种子账号）证据见 `docs/test/C-01_站内信E2E_2026-12-30.md`。
- `test_order_flow.py`：#9 种子商品下单→确认→完成→运营指标专项证据见 `docs/test/C-02_订单主链路E2E_2026-12-30.md`。
- `test_chat_concurrency_mysql.py`：真实 MySQL REPEATABLE-READ 并发会话回归，证据见 `docs/test/C-01_站内信并发回归_2026-12-30.md`。

## 5. 验证边界

- 本轮真实浏览器主流程已覆盖正常路径；未覆盖取消、拒绝、并发锁单、支付幂等等异常/并发分支，相关证据由 C-02、D-01、QA-02 及后端自动化测试提供，不在本报告中冒充已由 Selenium 执行。
- 本轮测试发现并修复的唯一测试脚本问题：精简环境中 Edge 二进制探测为空，已为 Selenium 显式指定 `msedge.exe` 路径（仅测试基础设施，不涉及产品代码）。
- 当前证据已可支持 #12 主流程验收与 #42 真实订单完成→评价联调；是否关闭 Issue 由责任人复核与非作者评审后决定。
