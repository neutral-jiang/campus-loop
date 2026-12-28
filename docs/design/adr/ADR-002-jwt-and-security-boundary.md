# ADR-002：使用无状态 JWT，并拆分公共权限基础设施与账户业务

**状态：** 已按 PR #21 实现基线修订，待 #2 评审记录归档
**日期：** 2026-12-28
**决策人：** 全组（高泽已实现公共安全层）
**关联：** 最小开工契约 v0.1、Issue #3、#5、#14、PR #21

## 背景

系统有 `USER`、`MERCHANT`、`ADMIN` 三类角色，存在越权风险。原分工中高泽负责后端脚手架、郭浚文负责账户业务，如果双方都实现 JWT、登录和权限，会出现重复接口和互相覆盖。课程环境没有 Redis，且需要快速本地部署。

## 决策

1. 使用 **JWT Bearer Token** 做无状态认证；默认有效期 **720 分钟（12 小时）**，可用环境变量 `CAMPUS_LOOP_JWT_EXPIRE_MINUTES` 配置；客户端在退出时删除 Token，不提供刷新 Token 和服务端黑名单。
2. **高泽 #3 提供公共权限基础设施**：`com.campusloop.security.JwtTokenService`（签发与验签的**实现**）、`AuthInterceptor`、`@PublicEndpoint`、`@RequireRole`、`@CurrentUser`/`LoginUser`、`UserStatusValidator` 端口、统一 401/403 响应。**不提供 `/auth/register`、`/auth/login` 业务接口和用户业务**；Token 工具不是登录接口，是供 #5 调用的公共能力。
3. **郭浚文 #5 提供认证业务**：注册、校验用户名/密码、BCrypt 哈希、停用账号拒绝；登录成功后调用 `JwtTokenService.generate(LoginUser)` 签发 Token。A 域不另写 JWT 密钥、算法、过期逻辑或过滤器，前端退出只清本地 Token。
4. **冻结的 Java 签名（已由 PR #21 实现）：**

   ```java
   package com.campusloop.security;

   @Service
   public class JwtTokenService {
       public String generate(LoginUser user);   // 含 sub/username/role/iss/iat/exp
       public LoginUser parse(String token);     // 非法/过期/篡改抛 BusinessException.unauthorized → 401
   }
   public record LoginUser(Long id, String username, String role) {}
   ```

   初始金标准：`JwtProperties(secret, issuer, expireMinutes)`；密钥至少 32 字节；`parse` 校验签名、issuer、过期。接口调整先改契约并通知 #3/#5。
5. **账号状态通过端口解耦**：`security` 包只定义 `UserStatusValidator { boolean isEnabled(Long userId); }`，拦截器通过端口检查账号状态；A 域提供 Spring Bean（如 `UserAccountStatusValidator`）委托 `UserQueryService.isEnabled`。`security/common` 不 import 业务域包，保证 #3 的公共基线可独立编译、启动和测试，不形成 `common ↔ A` 循环。
6. **认证入口与角色：** `AuthInterceptor` 拦截 `/api/**`；未标 `@PublicEndpoint` 的接口默认要求 Bearer；`@RequireRole` 做角色校验；资源归属仍由各域 Service 校验。`/api/v1/admin/**` 仅 `ADMIN`。公开白名单以各 Controller 的 `@PublicEndpoint` 为准。
7. 密钥通过环境变量 `CAMPUS_LOOP_JWT_SECRET` 注入；仓库只保留开发默认占位配置并明确生产必须覆盖。密码使用 BCrypt，不记录明文或 Token。

## 备选方案

| 方案 | 优点 | 缺点/不采用原因 |
|---|---|---|
| 服务端 Session + Redis/内存 | 能立即失效，生态成熟 | 当前不引入 Redis；内存 Session 跨进程/重启丢失，且与前后端分离、令牌约定不一致 |
| 每个域自行签发/验证 Token | 初期不用统一接口 | 必产生多套密钥、格式和失效逻辑，违背单一权限基础设施 |
| 公共层连注册登录一并实现 | 集中 | 与已确认的公共层/A 域职责冲突，账号业务应由 A 域统一维护 |
| 过滤器直接注入 A 域 `UserQueryService` | 少一个接口 | `common/security → A → common` 循环，公共基线无法独立构建测试 |
| **公共 JWT 工具 + 拦截器 + 端口；A 域负责认证业务（采用）** | 单点实现、权限一致、无状态易部署、公共层可独立 | 退出靠客户端删 Token；停用检查需一次端口查询；A 未接入时端口可选注入是过渡状态 |

## 后果

- `JwtTokenService` 已由 PR #21 实现并测试；#5 直接调用 `generate`，不复制密钥或 JWT 逻辑。#3 已有 `JwtTokenServiceTest`、`AuthInterceptorTest`；#5 需用真实/模拟 Token 工具测登录、停用、错误凭据与“登录→受保护接口”。
- 账号状态端口 `UserStatusValidator` 在 A 域接入前通过 `ObjectProvider` 可选注入（仅为公共层独立基线/单测）；**A 实现并部署后必须有该 Bean**，否则停用账号的旧 Token 不会被拒绝。验收环境须验证 Bean 加载及“停用后旧 Token 401”；端口返回 false/用户不存在必须 401，校验异常不得放行。可后续把依赖改为必需，实现严格 fail-closed。
- Token 无刷新/黑名单，退出后旧 Token 在默认 12 小时有效期内理论上仍可用；通过较短有效期和停用检查缓解，课程演示接受该限制。**不要把“注销 Token 立即失效”写入测试验收。**
- 每个已认证请求会经 `UserStatusValidator` 检查用户存在与启用状态，性能测试 #13 需覆盖；如后续需要缓存，只能作为读优化，不得改变失效语义。
- 角色与资源归属由后端各域校验，不能只靠前端隐藏菜单。
