# 开发阶段 AI 使用记录（C-02 订单服务）

**项目：** 校园循环经济交易平台（campus-loop）
**阶段：** 系统实现
**日期：** 2026-12-30
**责任人：** 李金平（@jipi151）

> 状态：AI 生成的订单服务增量，已在本地完成单元/集成/并发测试；尚未完成组员评审、真实 MySQL 全链路和前端页面，不写成“#9 已验收”。

## 1. 使用记录

| 项目 | 记录 |
|---|---|
| 工具/模型 | DeepSeek Harness（deepseek-flash） |
| 使用任务 | 在前置 B 接口（PR #37）合入后，实现 C-02 订单主流程、HTTP 接口与测试 |
| 输入依据 | Issue #9、`docs/design/最小开工契约_v0.1.md`、A 域 `UserQueryService`、B 域 `ItemQueryService`/`ItemStateService`、D 域 `MembershipQueryService` |
| 生成内容 | `OrderService` 接口与实现；`OrderController`；`OrderCreateRequest`/`OrderRejectRequest`；`OrderView`；下单、确认/拒绝/取消/完成 7 个接口；10 个 Mockito 单测、4 个 MockMvc+H2 流程测试、1 个并发抢单集成测试 |
| 实际验证 | `mvn -Djacoco.skip=true test`：全量 138 tests 通过（C 域新增 15 个）；其中并发测试真实使用 Spring 事务、H2 行锁和 B 域条件更新，两个买家抢占同一商品只成功一单，另一请求为 409 |
| 人工验证方式 | 待李金平复核代码、测试和接口行为；下一步需在团队 JDK 21/MySQL 环境跑完整主链路和前端联调 |
| 人工修改内容 | 待评审后填写 |
| 责任承担 | 李金平对订单服务实现、测试结论和后续集成负责 |

## 2. 边界与未完成项

- 前端买家/商家订单页尚未实现；本次只交付后端订单 API。
- `PlatformMetricsProvider` 尚未实现，D 域统计仍不能读取 C 域订单指标。
- 当前本机为 JDK 24；项目目标为 Java 21，需在团队环境复跑 `mvn verify` 和 JaCoCo。
- 真实 MySQL/HTTP 下单→确认→完成链路尚未执行；H2 并发测试不能替代最终 MySQL 验收。
- 严禁把本记录当作 #9 已完成或已关闭的证明。
