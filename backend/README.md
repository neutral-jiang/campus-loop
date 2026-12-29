# Campus Loop 后端

Spring Boot 3.3.5 + Java 21 + MyBatis-Plus + MySQL 8 的模块化单体后端。公共层与 D 域（会员、模拟支付、运营数据）由高泽负责。

## 环境要求

- JDK 21
- Maven 3.9.x
- MySQL 8.x，数据库 `campus_loop`，字符集 `utf8mb4`

本地开发环境变量（均可选，默认值见 `src/main/resources/application.yml`）：

| 变量 | 说明 |
|---|---|
| `CAMPUS_LOOP_DB_URL` | JDBC 地址，默认连接本机 `campus_loop` |
| `CAMPUS_LOOP_DB_USERNAME` | 数据库用户名，默认 `root` |
| `CAMPUS_LOOP_DB_PASSWORD` | 数据库密码，本地默认空 |
| `CAMPUS_LOOP_SERVER_PORT` | 后端端口，默认 `8080` |
| `CAMPUS_LOOP_JWT_SECRET` | JWT 签名密钥，至少 32 字节；生产环境必须覆盖 |
| `CAMPUS_LOOP_JWT_EXPIRE_MINUTES` | Token 有效期（分钟），默认 `720` |
| `CAMPUS_LOOP_UPLOAD_DIR` | 上传文件目录，默认 `./uploads` |

不要提交真实的 `application-local.yml`、数据库密码或 JWT 密钥。

## 启动与验证

```powershell
# 以下命令均从仓库根目录开始执行；cmd /c 用于让 PowerShell 支持 < 重定向
# 1. 初始化数据库（全新库；001_schema.sql 已包含 conversation 唯一键）
cmd /c "mysql -uroot -p < deploy\sql\001_schema.sql"
cmd /c "mysql -uroot -p campus_loop < deploy\sql\002_seed.sql"

# 已有库升级（2026-12-29 前创建、尚无 conversation 唯一键时执行一次）
cmd /c "mysql -uroot -p campus_loop < deploy\sql\conversation_unique.sql"

# 2. 进入后端目录并运行测试（含 JaCoCo 覆盖率门禁）
cd backend
mvn verify

# 3. 启动
mvn spring-boot:run
```

常用地址：

- 健康检查：`GET http://localhost:8080/api/v1/health`（公开）
- OpenAPI：`http://localhost:8080/v3/api-docs`
- Swagger UI：`http://localhost:8080/swagger-ui.html`

### 演示数据

`002_seed.sql` 仅用于本地演示和联调，可重复执行。种子账号密码统一为 `Campus@123`
（BCrypt 存储），供 A 域登录接口与 JMeter 测试使用：

| 用户名 | 角色 |
|---|---|
| `admin` | ADMIN |
| `merchant_demo` | MERCHANT |
| `student_demo` | USER |
| `student_buyer` | USER |

## D 域接口（会员、模拟支付、运营数据）

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/api/v1/membership/plans` | 公开 | 会员套餐列表，当前仅 MONTHLY（9.90 元/30 天） |
| GET | `/api/v1/membership/me` | 登录 | 当前用户会员有效性 |
| POST | `/api/v1/membership/orders` | USER/MERCHANT | 创建会员订单，金额与时长由服务端套餐决定 |
| POST | `/api/v1/membership/orders/{orderId}/pay` | USER/MERCHANT | 模拟支付，`result=SUCCESS/FAILED`；PAID 重复调用幂等，FAILED/CANCELLED 返回 409 |
| POST | `/api/v1/membership/orders/{orderId}/cancel` | 订单所有者 | 取消 PENDING 会员订单；其他状态返回 409 |
| GET | `/api/v1/membership/orders` | USER/MERCHANT | 当前用户会员订单分页 |
| GET | `/api/v1/admin/membership/orders` | ADMIN | 全部会员订单分页 |
| GET | `/api/v1/admin/analytics/overview` | ADMIN | 运营概览，可按 `from`/`to` 传日期 |

- 会员有效期由已支付订单的最大 `valid_until` 推导，续费从当前有效期末尾顺延；不额外维护会员账户表。
- 模拟支付不会调用真实渠道；`PAID` 订单重复支付直接返回原结果，不会重复延长或重复计入收入。
- 运营概览中的交易订单指标和热销分类需要 B/C 域实现 `PlatformMetricsProvider` 后自动出现；未实现时 `metricsAvailable=false`，会员收入与订单数仍由 D 域提供。
- MySQL 使用 `DATETIME` 秒精度，`TimeUtils.now()` 已统一截断到秒，避免响应时间和入库时间差 1 秒。

## 公共层约定

- 统一响应：`ApiResponse<T>`，成功 `code=0`，失败 HTTP 状态码与 `code` 一致。
- 分页：`PageQuery` 默认第 1 页、每页 10 条，最大 100 条；`PageResult<T>` 返回 `items/total/page/pageSize`。
- 异常：业务错误抛 `BusinessException`，由 `GlobalExceptionHandler` 转为统一响应。
- 认证：除 `@PublicEndpoint` 标记的接口外，`/api/**` 默认要求 `Authorization: Bearer <token>`。
- 权限：控制器或方法上使用 `@RequireRole({"ADMIN"})` 等限定角色；业务层仍须校验数据归属。
- 当前用户：控制器方法参数使用 `@CurrentUser LoginUser user`。
- 账号停用校验：A 域必须实现 `UserStatusValidator` Bean；拦截器在 Bean 缺失或校验异常时按未认证（401）处理（fail-closed）。
- JWT 签发由 A 域的登录接口调用 `JwtTokenService.generate(LoginUser)`；其他模块只校验，不重复签发。
- Token payload 约定：`sub` 为用户 ID 字符串，`username`、`role` 为用户信息，`iss` 为配置的 issuer，`exp` 为过期时间；HMAC 密钥由 `secret` 的 UTF-8 字节生成。

## 相关代码入口

- `com.campusloop.common.api`：统一响应、分页
- `com.campusloop.common.exception`：业务异常与全局异常处理
- `com.campusloop.security`：JWT、拦截器、当前用户、权限注解
- `com.campusloop.common.config`：MyBatis-Plus、OpenAPI、CORS 等配置
- `com.campusloop.health`：健康检查
- `docs/modules/`：模块说明与接口约定（后续按域维护）
