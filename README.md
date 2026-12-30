# campus-loop

可持续校园循环经济交易平台（《软件系统开发实践》第 9 题）。

## 项目简介

面向校园内部的二手物品交易系统，支持管理员、普通用户、商家三类角色：

- 普通用户：注册登录、会员与模拟支付、浏览/搜索商品、站内信、下单、评价。
- 商家：发布/编辑二手商品（多图、富文本）、订单确认/拒绝、线下交易。
- 管理员：用户/商家维护、公告/新闻、交易与碳减排数据看板。

## 技术栈

- 后端：Java 21、Spring Boot 3.3.5、MyBatis-Plus、MySQL 8.x、Maven 3.9
- 前端：Vue 3、Vite、TypeScript、Element Plus、Axios、Vue Router、Pinia、ECharts
- 测试：JUnit 5、Mockito、MockMvc、JaCoCo、Selenium、JMeter

## 快速开始（后端）

环境要求：JDK 21、Maven 3.9.x、MySQL 8.x。详细说明见 [后端 README](backend/README.md)。

```powershell
# 以下命令均从仓库根目录开始执行；cmd /c 用于让 PowerShell 支持 < 重定向
# 1. 初始化数据库（全新库；001_schema.sql 已包含 conversation 唯一键）
cmd /c "mysql -uroot -p < deploy\sql\001_schema.sql"
cmd /c "mysql -uroot -p campus_loop < deploy\sql\002_seed.sql"

# 已有库升级（2026-12-29 前创建、尚无 conversation 唯一键时执行一次）
cmd /c "mysql -uroot -p campus_loop < deploy\sql\conversation_unique.sql"

# 2. 运行后端测试与打包
cd backend
mvn verify
mvn package

# 3. 使用本地 MySQL 连接启动（按需覆盖环境变量）
$env:CAMPUS_LOOP_DB_PASSWORD = "你的本地密码"
$env:CAMPUS_LOOP_JWT_SECRET = "至少32字节的本地开发密钥"
mvn spring-boot:run
```

可覆盖的主要环境变量：

| 变量 | 说明 |
|---|---|
| `CAMPUS_LOOP_DB_URL` | JDBC 地址，默认 `jdbc:mysql://localhost:3306/campus_loop?...` |
| `CAMPUS_LOOP_DB_USERNAME` / `CAMPUS_LOOP_DB_PASSWORD` | 数据库用户名 / 密码，默认 `root` / 空 |
| `CAMPUS_LOOP_SERVER_PORT` | HTTP 端口，默认 `8080` |
| `CAMPUS_LOOP_JWT_SECRET` | JWT 签名密钥，至少 32 字节；生产环境必须覆盖 |
| `CAMPUS_LOOP_JWT_EXPIRE_MINUTES` | Token 有效期（分钟），默认 `720` |
| `CAMPUS_LOOP_UPLOAD_DIR` | 上传目录，默认 `./uploads` |

启动后可访问：

- 健康检查：`GET http://localhost:8080/api/v1/health`
- OpenAPI：`http://localhost:8080/v3/api-docs`
- Swagger UI：`http://localhost:8080/swagger-ui.html`

认证边界：公共层提供 `JwtTokenService.generate(LoginUser)` 签发工具、JWT 校验、当前用户解析和角色校验；A 域提供注册、登录、管理员用户/商家维护与公告管理接口，并实现 `UserStatusValidator` 供拦截器校验账号状态（PR #27、#30 已合入 main）。JWT claim 约定与模块说明见 [后端 README](backend/README.md)。

本地凭据放在被忽略的 `application-local.yml` 或环境变量中，不要提交真实密码、JWT 密钥或 Token。

## 前端（开发与静态部署）

开发模式（Vite 代理到后端 8080）：

```powershell
cd frontend
npm install
npm run dev   # http://localhost:5173；/api、/uploads 代理到 http://localhost:8080
```

静态部署（课程演示：JAR + 前端 `dist` + MySQL，同源反向代理）：

```powershell
# 1. 后端按上文打包并启动（默认 8080；如需其他端口，设置 CAMPUS_LOOP_SERVER_PORT）
# 2. 构建前端
cd frontend
npm ci
npm run build
cd ..
# 3. 启动静态前端与同源代理（Node 18+，无第三方依赖）
node deploy/serve-frontend.mjs
# 默认 http://127.0.0.1:8081；/api、/uploads 反向代理到 http://127.0.0.1:8080
# 后端端口不同时可覆盖：
# $env:OPS_BACKEND_URL='http://127.0.0.1:18080'; node deploy/serve-frontend.mjs
```

> `deploy/serve-frontend.mjs` 仅用于本地静态部署与验收，不替代生产反向代理；生产环境请使用 Nginx 等，将 `/api`、`/uploads` 转发到后端并开启 HTTPS。

静态服务环境变量：

| 变量 | 说明 |
|---|---|
| `OPS_WEB_PORT` | 静态前端监听端口，默认 `8081` |
| `OPS_BACKEND_URL` | 后端地址，仅支持 `http://`，默认 `http://127.0.0.1:8080` |
| `OPS_DIST` | 前端构建产物目录，默认 `frontend/dist`；启动前会检查 `index.html` 是否存在 |

完整的前置条件、数据库初始化/重置、启动/停止、故障排查与回退方案见 [本地部署与运行指南](docs/deployment/本地部署与运行.md)。OPS-01 的 18 项部署冒烟脚本为 `tests/ops/ops_deploy_smoke.py`。

## 协作与计划

- [团队协作与接口约定 v1.0](docs/planning/团队协作与接口约定_v1.0.md)
- [项目倒排计划 v1.0](docs/planning/项目倒排计划_v1.0.md)
- AI 使用记录：`docs/ai/`

最终交付节点：2026-12-30 17:00 功能冻结，2026-12-31 09:30 代码冻结，2026-12-31 11:30 前提交；31 日下午答辩。

## 当前状态

- 2026-12-28：后端公共脚手架与 D 域（会员、模拟支付、运营统计）已通过 PR 合并；公共层提供 JWT 签发工具 `JwtTokenService.generate`（供 A 域登录调用），不包含注册、登录等 HTTP 接口。
- 2026-12-29/30：A 域前后端、前端公共层、D-01 会员前端与六类分类、B 域商品与评价/信誉、C-02 订单后端主流程（PR #43）、conversation 唯一键迁移与 D-01 复验记录已合并；C-02 订单前端、C-01 站内信、D-02 看板等仍在推进，以 main 与 Issue 状态为准。
- 各业务域（账户/商品/交易等）以仓库 Issue 和各域 PR 的合并状态为准；尚未合并的能力不视为已完成。
- 后端构建、测试与数据库启动步骤见上；性能与并发测试材料后续放在 `tests/performance/`、`docs/test/`。
