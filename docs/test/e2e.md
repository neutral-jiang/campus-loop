# QA-01 / Issue #12 Selenium 端到端测试记录

- **执行日期：** 2026-12-30（Asia/Shanghai）
- **负责人/执行人：** 范雪涵（`noctis5258`）；本轮由 AI 编码代理在本机实际执行，责任人仍需复核并提交 PR 评审。
- **代码版本：** `feat/review` 分支 `909f601`（已 rebase 到最新 main `b38ea5b`，包含 PR #37 后续修复与审阅修订；分支尚未合并到 main）。
- **关联：** Issue #12、PR #37；前置 B 域接口提交 `78b15ca`。
- **结论：** 已执行 5 组真实浏览器用例全部通过，0 失败；**2 项主流程因 C 域 #8/#9 未合入而 BLOCKED，整体为 PARTIAL，Issue #12 仍不能关闭。**

## 1. 环境与运行方式

| 项目 | 实际值 |
|---|---|
| 操作系统 | Windows |
| 浏览器 | Microsoft Edge 159.0.4402.78，headless，Selenium 4.55.0（Selenium Manager 自动匹配驱动） |
| Python | 3.12.14 |
| 前端 | Vite 开发服务 `http://127.0.0.1:5173`，Node v26.15.1 |
| 后端 | `mvn verify` 生成的 Spring Boot JAR，`http://127.0.0.1:8080`，JDK 21 |
| 数据库 | 独立隔离库 `campus_loop_bverify`，MySQL 5.7.26（`127.0.0.1:3306`） |
| 数据库来源 | 空库导入 `deploy/sql/001_schema.sql` + `002_seed.sql`；仅为兼容本机 MySQL 5.7，临时将排序规则和种子 UPSERT 改为可执行语法，未修改仓库 SQL |
| 上传目录 | 工作区外置目录，未写入仓库/Git |
| 开始时间 | 2026-12-30 10:18:18（Asia/Shanghai，取自 JSON `executedAt`） |
| 总耗时 | 约 59 秒（`e2e-result.json.durationMs=58688`） |

脚本与复现说明见 [tests/e2e/README.md](../../tests/e2e/README.md)。运行命令要点：

```powershell
python -X utf8 tests/e2e/test_campus_loop.py `
  --base-url http://127.0.0.1:5173 --backend-url http://127.0.0.1:8080 `
  --output-dir docs/test/evidence/e2e `
  --mysql "<mysql.exe>" --db-name campus_loop_bverify --db-port 3306 --db-user root `
  --allow-db-fixtures
```

`--allow-db-fixtures` 仅用于 B 域评价入口夹具；脚本拒绝在库名不含 `e2e`/`verify` 的数据库执行该夹具。

## 2. 用例结果

| 用例 | 结果 | 真实动作与断言 |
|---|---|---|
| `USER-REGISTER-LOGIN` | PASS | `/register` 注册普通用户 → 跳 `/login` → 登录 → 仅 USER 显示“订单评价” → `/my/reviews` 空态“暂无可评价的已完成订单” |
| `MERCHANT-MEMBERSHIP-PUBLISH` | PASS | 注册商家、登录 → 会员中心显示“模拟支付/未开通” → 创建会员订单 → 模拟支付成功 → 显示“有效会员” → 发布表单上传两张 PNG → 提交发布 → “我的商品”显示在售 → 进入编辑页回填标题和两张图片 → 改价 12.34→13.57 保存 → 列表价格更新 |
| `PUBLIC-SEARCH-DETAIL` | PASS | 游客 `/items` 按唯一关键词搜索并命中最新生商品 → 进入详情 → 标题、`¥13.57`、分类“图书教材”、两张实际可加载图片、富文本 `<b>/<em>` 均渲染 |
| `BUYER-REVIEW` | PASS | 使用明确标注的已完成订单夹具 9100 → `student_demo` 从 `/my/reviews` 点“去评价” → 选 5 星、填文字、提交 → 显示成功 → 进入商家页，新评价、买家昵称“同学甲”、评价数从 1 更新为 2 → 返回入口显示“已评价/查看评价” → HTTP 信誉接口与 MySQL 均核对为新增 1 条 |
| `ROLE-SWITCHING` | PASS | 同一浏览器 `admin` 登录 → `/admin/users` 正常、无“订单评价/会员中心”菜单、访问 `/my/reviews` 被守卫到 `/403` → 退出切 `merchant_demo` 登录，访问 `/my/reviews` 同样 `/403` → 退出切 `student_demo` 登录，评价菜单与页面可用 |
| `FLOW-CHAT` | BLOCKED | OpenAPI 无 `/api/v1/conversations`，C 域 #8 未合入；未伪造站内信通过 |
| `FLOW-ORDER` | BLOCKED | OpenAPI 无 `/api/v1/orders`，C 域 #9 未合入；未执行真实下单锁单/商家确认/买家完成/再评价，不使用 SQL 夹具冒充 |

汇总：`passed=5, failed=0, blocked=2, status=PARTIAL`。脚本退出码 2 即表示“已执行全过但完整主流程被阻塞”，不是测试失败，也不是完整通过。

## 3. 数据库与证据核对

- 商家侧：新发布商品最终 `price=13.57, status=ON_SALE`；两张图片为通过真实 `/api/v1/items/images` 上传的相对 URL，保存后详情可加载、编辑后仍保留。
- 评价侧：`review` 表最终有种子评价 1 条 + 本轮评价 1 条（`order_id=9100, reviewer_id=3, seller_id=2, rating=5`）；`/api/v1/merchants/2/reputation` 返回 `reviewCount=2, averageRating=5.0`。
- 订单夹具只插入/清理 `trade_order.id=9100` 与该单评价；未修改种子订单 1/2/3，不代表真实下单链路。
- 浏览器应用来源的 SEVERE 控制台日志：**0 条**；另有 14 条 Edge 自身 MSN 新标签后台页的 CSP/unload 消息，被单独计数为 `browserConsoleIgnoredEdgeNoise`，不属于 campus-loop。
- 原始结果：[e2e-result.json](evidence/e2e/101720a8/e2e-result.json) · [console.log](evidence/e2e/101720a8/console.log)

## 4. 截图证据

- [新用户评价入口空态](evidence/e2e/101720a8/screenshots/01-user-review-empty.png)
- [商家模拟支付后有效会员](evidence/e2e/101720a8/screenshots/02-merchant-membership-active.png)
- [商家发布成功：我的商品](evidence/e2e/101720a8/screenshots/03-merchant-item-published.png)
- [商家编辑保存后价格 13.57](evidence/e2e/101720a8/screenshots/03b-merchant-item-edited.png)
- [公开详情：多图、富文本、分类、价格](evidence/e2e/101720a8/screenshots/04-public-item-detail.png)
- [买家评价提交成功](evidence/e2e/101720a8/screenshots/05-buyer-review-submitted.png)
- [商家信誉与评价更新](evidence/e2e/101720a8/screenshots/06-seller-reputation-updated.png)
- [管理员用户页](evidence/e2e/101720a8/screenshots/07-admin-users.png)
- [管理员访问买家评价页被拒绝](evidence/e2e/101720a8/screenshots/08-admin-role-guard.png)

## 5. 本轮真实运行发现并修复的问题

1. **#6 商品发布在真实 MySQL 上 500**：`ItemImage` 实体写入了生产表不存在的 `updated_at`（H2 测试 schema 多出此列而掩盖），发布商品保存图片时 SQL 异常。已移除实体/schema 错误列，真实发布与编辑通过。
2. **#6 公开详情在真实 MySQL 上 500**：类级只读事务中调用 `updateById` 增加浏览量，被 MySQL 只读连接拒绝。已为详情方法开启写事务，并改为仅原子递增 `view_count` 的 SQL，避免覆盖订单锁定的状态。
3. **#6 编辑页不回填**：原页面只有注释“待详情接口回填”。已增加商家本人详情接口与前端加载，真实编辑流水通过；同时后端编辑/重新上架补齐有效会员校验与条件更新，防止并发覆盖 `LOCKED/SOLD`。
4. 自测脚本本身的三处问题（登录密码框无 placeholder、评价页 textarea 选择器、403 页无退出按钮）已修正后复跑；不属于产品缺陷。

## 6. 未覆盖 / 阻塞 / 后续

- 真实站内信、下单锁单、商家确认/拒绝、买家取消/完成、完成后从订单流进入评价：依赖 C 域 #8/#9，目前 main 仅《订单域最小骨架》，无 `OrderController`/`OrderService`/聊天控制器；**不能声称主交易闭环通过**。
- 本轮 B 域评价真实浏览器测试使用已完成订单 SQL 夹具，验证的是“评价入口/提交/展示/信誉更新”这一段，不是订单状态机本身。
- 管理端用户停用旧 Token、公告、统计看板不在本轮脚本范围；由 A/D/QA-03 各自证据负责。
- 发现应用缺陷时应关联负责人并复测；本轮真实运行发现的 #6 两项已在本分支修复，但 #6 原 PR 已合并，需在 PR #37 评审中由非作者核对这些追加修复。
