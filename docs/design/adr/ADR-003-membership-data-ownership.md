# ADR-003：会员有效期由 D 域会员订单推导，避免跨域写用户表

**状态：** 已按 PR #21 实现基线修订，待 #2 评审记录归档
**日期：** 2026-12-28
**决策人：** 全组（高泽已实现 D 域）
**关联：** 最小开工契约 v0.1、Issue #5、#10、#11、PR #21

## 背景

需求分析类模型中，用户与会员有效期概念上关联；但 `sys_user` 由 A 域维护，会员延期由 D 域处理。如果 D 域直接更新 `sys_user.membership_expire_at`，会违反“一张表只有一个写入域”的边界，并让 A/D 的迁移和权限耦合。会员资格还会被 B 域（发布商品）、C 域（下单）查询，必须有唯一可信来源。

PR #21 已实现 D 域：不设单独的会员账户表，`membership_order` 每笔订单记录 `valid_from`/`valid_until`，由已支付订单推导当前资格。本 ADR 记录采用该实现，并说明它如何满足一致性与并发要求。

## 决策

- A 域的 `sys_user` 只保存账号：`username`、`password_hash`、`nickname`、`role`、`status`（ACTIVE/DISABLED）和时间戳，**不存会员有效期**；
- D 域拥有 `membership_order(order_no, user_id, plan_code, plan_name, amount, duration_days, status, valid_from, valid_until, paid_at, ...)`；只有会员/支付服务写入。**不建立 `user_membership` 表。**
- 有效会员统一判断为：该用户所有 `status=PAID` 的会员订单中，`MAX(valid_until) > 当前时间`（严格大于；无 PAID 记录或已过期即无效）。B/C 通过 `com.campusloop.membership.api.MembershipQueryService.isActive(userId)` 查询，不复制规则、不直接读表。
- 支付成功时在同一事务中先执行 `SELECT * FROM membership_order WHERE user_id=? ORDER BY id FOR UPDATE`，锁定该用户全部会员订单，再以同一个 `now` 计算：`valid_from = max(now, 当前已支付订单的最大 valid_until)`、`valid_until = valid_from + 30 天`（需求方案），写入本订单 `status=PAID, paid_at=now`。每个 `PAID` 订单只延期一次。
- 同一订单重复/并发支付：后进入的事务在锁释放后读到 `PAID`，直接幂等返回，不再延期；同一用户两笔不同 `PENDING` 订单并发支付：锁定同一组用户订单行串行化，第二笔读到第一笔的新 `valid_until` 后继续顺延，最终到期时间累加 60 天；一次购买只有一笔订单时也不存在“首次插入会员行”的冲突，因为不存在单独会员行。
- `FAILED`/`CANCELLED` 为终态、不延期、不可再次支付；`PENDING` 可取消。**PR #21 当前 `MockPaymentServiceImpl` 仍允许 `FAILED` 再次成功、且缺 cancel 接口，已作为合并前修改意见反馈高泽；以修复后的实现为准。**
- 管理员维护用户信息不提供直接修改会员到期时间的接口；只有模拟支付成功会改变 `membership_order` 的有效期字段。

## 备选方案

| 方案 | 说明 | 不采用原因 |
|---|---|---|
| `membership_expire_at` 留在 `sys_user` | 用户查询直接带出 | D 域必须写 A 域表；权限/迁移/代码归属混在一起 |
| A 域提供修改会员到期接口供 D 调用 | 维持 A 表所有权 | D 的支付事务要跨域调用 A；A 承担非本域业务规则，仍易分裂 |
| D 域单独维护 `user_membership(expire_at)` | 一个用户一行，查询简单 | 需额外维护聚合行；首次并发插入/不同订单并发续期需原子 upsert 或锁两行；PR #21 已用订单行锁实现并通过测试，单表推导更简单、可审计 |
| **D 域会员订单记录每次有效期、推导当前资格，统一查询服务（采用）** | 写边界唯一、每笔支付可追溯；无需额外 upsert；B/C 统一查询 | 资格查询需扫描/索引 `membership_order(user_id,status,valid_until)`；B/C 每次发布/下单多一次 Service 查询；管理员不能直接改到期时间 |

## 后果

- 需求规格 §1.2、§4.1、§6.1 与分析类图已改为引用 `membership_order.valid_until` 与 `MembershipOrder`；`sys_user` 不持有会员字段，不再出现 `user_membership`。
- 订单创建前必须调用 D 的资格查询；测试覆盖无会员、过期、有效、续费叠加、同一订单并发、同一用户多订单并发、失败/取消不可再付、到期边界。
- 统计域只读自己的 `membership_order` 计算会费收入，不写；其他域不直接写会员订单。`verified` 的并发结论需要 #13 JMeter 实测和数据库前后核对，不能仅凭静态分析。
- 若未来需要管理员调整到期时间、退款或会员等级，应新增专门业务用例、审计和订单记录，不可绕过支付状态直接改表。
- 本决策是对 AI 预评审 B-01/B-05 建议的**实现对齐替代方案**：原建议为 `user_membership` 原子 upsert；项目在 12/28 决定保留高泽已验证的订单行锁实现（详见 `reviews/requirements_design_review_r2.md` 的复核结论）。
