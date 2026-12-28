-- QA-02 数据库核对 SQL（在对应 JMeter 场景前后分别执行，保存输出）
-- 说明：admin 页面统计包含 002_seed.sql 的演示数据（例如旧的 99.00 年度会员单），
-- 因此不要把所有 PAID 会员单总额直接等同于本轮会员支付基线收入。

USE campus_loop;
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------
-- 一、同一商品并发下单（item 9901）核对
-- ---------------------------------------------------------------------
-- 下单前：应看到 item.status=ON_SALE，且该商品没有有效 trade_order。
SELECT id, title, status, price, updated_at
FROM item
WHERE id = 9901;

SELECT id, order_no, item_id, buyer_id, status, price, created_at
FROM trade_order
WHERE item_id = 9901
ORDER BY id;

-- 下单后：总订单数必须为 1；item 必须为 LOCKED。
SELECT COUNT(*) AS item_9901_total_orders,
       SUM(status IN ('PENDING_CONFIRM', 'CONFIRMED', 'COMPLETED')) AS active_orders
FROM trade_order
WHERE item_id = 9901;

SELECT id, status, updated_at
FROM item
WHERE id = 9901;

-- 结论判定：
-- item_9901_total_orders=1、active_orders=1、item.status=LOCKED；
-- JMeter 结果中 200 数量=1，409 数量=线程数-1（允许 200/409，其他状态视为失败）。
-- 若 409 之外仍有多个 200 或订单数>1，说明超卖/并发一致性缺陷。

-- ---------------------------------------------------------------------
-- 二、同一会员订单并发支付（membership_order 9999）核对
-- ---------------------------------------------------------------------
-- 支付前：状态必须为 PENDING，valid_from/valid_until/paid_at 均为 NULL。
SELECT id, order_no, user_id, amount, duration_days, status,
       valid_from, valid_until, paid_at
FROM membership_order
WHERE id = 9999;

-- 支付前记录该用户的会员有效期，作为 +30 天核对基线。
SELECT id, user_id, status, valid_until, paid_at
FROM membership_order
WHERE user_id = 9001
  AND status = 'PAID'
ORDER BY id;

-- 支付后：9999 必须只有一行且状态=PAID；只产生一次 9.90 元收入。
SELECT COUNT(*) AS idempotent_order_rows,
       SUM(status = 'PAID') AS paid_rows,
       SUM(CASE WHEN status = 'PAID' THEN amount ELSE 0 END) AS paid_amount
FROM membership_order
WHERE id = 9999;

SELECT id, order_no, status, amount, duration_days,
       valid_from, valid_until, paid_at
FROM membership_order
WHERE id = 9999;

-- 该用户全部 PAID 记录：把 9999 的 valid_from/valid_until 与支付前基线逐项对照，
-- 确认只新增一次 30 天延期（不出现多个 9999 或重复顺延）。
SELECT id, status, amount, duration_days, valid_from, valid_until, paid_at
FROM membership_order
WHERE user_id = 9001 AND status = 'PAID'
ORDER BY id;

-- 幂等核心断言：9999 的 valid_until 相比支付前只增加 30 天，且 paid_at 非空。
-- 若上一步记录了支付前有效期末日 base_until，则期望为 base_until + INTERVAL 30 DAY。
-- 100 个并发请求应全部返回 200（幂等返回同一成功结果），不能出现新的会员订单、
-- 多次金额入账或多次有效期顺延。

-- ---------------------------------------------------------------------
-- 三、普通基线场景的规模核对（供报告引用）
-- ---------------------------------------------------------------------
SELECT COUNT(*) AS users FROM sys_user WHERE id BETWEEN 9001 AND 9200;
SELECT COUNT(*) AS pending_items FROM item
WHERE id BETWEEN 9001 AND 9200 AND status = 'ON_SALE';
SELECT COUNT(*) AS pending_membership_orders FROM membership_order
WHERE id BETWEEN 9001 AND 9200 AND status = 'PENDING';
SELECT COUNT(*) AS active_memberships FROM membership_order
WHERE user_id BETWEEN 9001 AND 9200
  AND status = 'PAID'
  AND valid_until > NOW();

-- 支付基线执行后：所有 200 个待支付订单均应为 PAID。
SELECT COUNT(*) AS paid_baseline_orders
FROM membership_order
WHERE id BETWEEN 9001 AND 9200 AND status = 'PAID';
