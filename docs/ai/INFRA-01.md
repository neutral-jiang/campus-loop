# INFRA-01 AI 使用记录

- 责任人：高泽（GitHub `Yeal-cline`）
- 日期：2026-12-28
- 任务：Issue #3「搭建后端公共脚手架、JWT 校验与 OpenAPI」
- AI 工具：DeepSeek Harness（模型 `deepseek-flash`）
- 相关分支/PR：`feat/infra-01-backend-foundation`（PR #21，已合并）；`feat/infra-01-docs`（PR #22，已合并）；`fix/infra-01-review-followup`（PR #29，PR #22 评审意见修正）

## AI 参与内容

1. 初始化 `backend/`：Java 21、Spring Boot 3.3.5、Maven、MyBatis-Plus、MySQL 外置配置、OpenAPI/健康检查。
2. 实现统一响应 `ApiResponse`、业务异常、全局异常处理、参数校验与分页结构。
3. 实现 JWT 校验拦截器、`@CurrentUser`、`@RequireRole`、未登录/无权限统一响应和账号停用扩展点。
4. 实现 D 域会员套餐、会员订单、模拟支付幂等和运营概览，并补充 H2 集成测试。
5. 补充根 README、根 `.gitignore`、后端 README 和本 AI 使用记录。
6. 使用本机 JDK 21 / Maven 3.9.9 执行测试、打包和 MySQL 8.0.28 实跑验证；使用 GitHub API 创建 PR。

## 边界说明

按 DES-01《最小开工契约 v0.1》冻结的认证签名，公共层保留 `JwtTokenService.generate(LoginUser)`，供 A 域登录接口调用；公共层不提供注册、登录等 HTTP 接口。复核时曾按口头边界理解误删 `generate`，发现与 PR #20 契约冲突后已恢复，测试也恢复为调用 `generate`，不再保留测试专用签发器。A 域通过 `JwtProperties` 的密钥、issuer 和过期时间保持 claim 格式一致。

## 已实际执行的验证（PR #21 合并前基线；AI 代理，非人工）

> 注：以下为 PR #21 合并前的实测记录，当时 D 域会员套餐为 `YEARLY` / `99.00` 元 / `365` 天。PR #24 已把当前基线改为 `MONTHLY` / `9.90` 元 / `30` 天，当前数据库与种子数据以 `deploy/sql/002_seed.sql` 和 PR #24 为准。
>
> 2026-12-29 在当前 `main`（含 PR #24）复跑 `mvn verify`：`Tests run: 39, Failures: 0, Errors: 0`；JaCoCo 行覆盖 `451/497 = 90.7%`，分支覆盖 `118/174 = 67.8%`，覆盖率门禁通过。

| 验证 | 命令/操作 | 结果 |
|---|---|---|
| 后端测试与打包 | `mvn -s local-backend/settings.xml -f backend/pom.xml -B verify`（JDK 21.0.13.1+2，Maven 3.9.9） | `Tests run: 31, Failures: 0, Errors: 0`，BUILD SUCCESS |
| 覆盖率 | JaCoCo `target/site/jacoco/jacoco.csv` | 行覆盖 `412/460 = 89.6%`，方法覆盖 `127/146` |
| 真实 MySQL 启动 | MySQL 8.0.28，端口 3307，数据目录 `local-backend/mysql-campusloop-data` | `SELECT VERSION()` 返回 8.0.28，`campus_loop` 存在 |
| 应用连接 MySQL | 后端 jar，端口 18080 | `GET /api/v1/health` 返回 `200`，`database=UP`、`status=UP` |
| OpenAPI | `GET /v3/api-docs` | `200` |
| 公开接口 | `GET /api/v1/membership/plans` | `200`，返回 YEARLY 套餐 |
| 未登录 | `GET /api/v1/membership/me` 无 Token | `401`，统一响应 `{"code":401,"message":"请先登录","data":null}` |
| 无权限 | 普通 USER Token 调用管理员概览 | `403`，统一响应 `{"code":403,"message":"无权限访问","data":null}` |
| 管理权限 | ADMIN Token 调用管理员概览 | `200` |
| 支付幂等 | 对会员订单 3 连续两次 `POST /pay` `{"result":"SUCCESS"}` | 两次均 `200`，`paidAt`/`validUntil` 完全一致；`GET /membership/me` 有效 |
| 数据库核对 | 查询 `membership_order` 订单 3 | 状态 `PAID`，金额 `99.00`，`paid_at=2026-12-28 16:14:36` |

## 人工验证与修改记录

- [ ] 高泽按根 README 的“快速开始（后端）”在本机复跑 `mvn verify` 并确认测试结果。
- [ ] 高泽确认公共层与 A 域 Token 签发边界（公共层提供 `generate` 工具，不提供注册/登录 HTTP 接口）。
- [ ] 高泽检查根 README、根 `.gitignore` 与后端说明，确认无真实密钥入库。
- 说明：以上人工项在提交前如尚未勾选，应视为尚未完成；不得将 AI 自动执行等同于人工复核。非作者评审记录以 GitHub PR 为准。

## 未完成/限制

- A/B/C 域业务（注册登录、商品、交易订单等）不在本次公共层范围内，应以各域 PR 合并状态为准。
- 本次未执行 Hyper-V/Docker 部署；部署属于后续任务。
- PR #21 无组员正式 review，由作者合并；后续修复见 PR #24 与本次评审修正 PR。PR #22 的评审意见由后续小 PR 处理，合并不追溯此前流程。
