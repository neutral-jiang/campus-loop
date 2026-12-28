-- QA-02 / JMeter 独立测试数据准备（可重复执行）
-- 前置：已执行 deploy/sql/001_schema.sql 与 002_seed.sql。
-- 约定：性能测试账号 9001-9200、商品 9001-9200 与 9901、会员订单 9001-9500 与 9999。
-- 本脚本不使用真实密钥/真实个人信息，密码为演示密码 BCrypt 哈希。

USE campus_loop;
SET NAMES utf8mb4;

-- 清理上次性能测试数据及其依赖记录，仅处理预留 ID 范围。
DELETE FROM message
WHERE sender_id BETWEEN 9001 AND 9200
   OR receiver_id BETWEEN 9001 AND 9200
   OR conversation_id IN (
       SELECT id FROM conversation
       WHERE item_id BETWEEN 9001 AND 9901
          OR buyer_id BETWEEN 9001 AND 9200
   );

DELETE FROM conversation
WHERE item_id BETWEEN 9001 AND 9901
   OR buyer_id BETWEEN 9001 AND 9200;

DELETE FROM review
WHERE item_id BETWEEN 9001 AND 9901
   OR reviewer_id BETWEEN 9001 AND 9200;

DELETE FROM trade_order
WHERE item_id BETWEEN 9001 AND 9901
   OR buyer_id BETWEEN 9001 AND 9200;

DELETE FROM membership_order
WHERE id BETWEEN 9001 AND 9999
   OR user_id BETWEEN 9001 AND 9200;

DELETE FROM item_image
WHERE item_id BETWEEN 9001 AND 9901;

DELETE FROM item
WHERE id BETWEEN 9001 AND 9901;

DELETE FROM sys_user
WHERE id BETWEEN 9001 AND 9200;

-- 1..200 序号。
CREATE TEMPORARY TABLE perf_seq (n INT PRIMARY KEY);
INSERT INTO perf_seq (n)
WITH RECURSIVE seq (n) AS (
    SELECT 1
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < 200
)
SELECT n FROM seq;

-- 账号：perf_user_001..200，密码均为 Campus@123。
INSERT INTO sys_user
    (id, username, password_hash, nickname, role, status, email, reputation_score, created_at, updated_at)
SELECT 9000 + n,
       CONCAT('perf_user_', LPAD(n, 3, '0')),
       '$2a$10$D4jGYbFZWhsZTKMtxa79mOkT7zZ2OhDA/9Oarm4xGGrQkhXHtEIf6',
       CONCAT('性能账号', LPAD(n, 3, '0')),
       'USER',
       'ACTIVE',
       CONCAT('perf_user_', LPAD(n, 3, '0'), '@demo.local'),
       100,
       NOW(),
       NOW()
FROM perf_seq;

-- 普通下单基线：每个账号对应一个 ON_SALE 商品；独立同商品并发测试使用 9901。
INSERT INTO item
    (id, seller_id, category_id, title, summary, description, price, condition_level, status, view_count, created_at, updated_at)
SELECT 9000 + n,
       2,
       1,
       CONCAT('性能测试商品-', LPAD(n, 3, '0')),
       'JMeter 基线测试数据',
       '<p>JMeter 基线测试数据</p>',
       25.00,
       'GOOD',
       'ON_SALE',
       0,
       NOW(),
       NOW()
FROM perf_seq;

INSERT INTO item
    (id, seller_id, category_id, title, summary, description, price, condition_level, status, view_count, created_at, updated_at)
VALUES
    (9901, 2, 1, '同商品并发下单隔离测试商品', 'JMeter 同一商品并发下单测试', '<p>JMeter 同一商品并发下单测试</p>',
     88.00, 'GOOD', 'ON_SALE', 0, NOW(), NOW());

-- 有效会员：所有性能账号均有一份当前有效会员，避免商品下单/支付被“非会员”前置拦截。
INSERT INTO membership_order
    (id, order_no, user_id, plan_code, plan_name, amount, duration_days, status,
     valid_from, valid_until, paid_at, created_at, updated_at)
SELECT 9300 + n,
       CONCAT('PERF-ACT-', LPAD(n, 3, '0')),
       9000 + n,
       'MONTHLY',
       '月度会员',
       9.90,
       30,
       'PAID',
       DATE_SUB(NOW(), INTERVAL 1 DAY),
       DATE_ADD(NOW(), INTERVAL 29 DAY),
       DATE_SUB(NOW(), INTERVAL 1 DAY),
       NOW(),
       NOW()
FROM perf_seq;

-- 待支付会员订单：每个账号一笔，供会员支付基线使用。
INSERT INTO membership_order
    (id, order_no, user_id, plan_code, plan_name, amount, duration_days, status,
     valid_from, valid_until, paid_at, created_at, updated_at)
SELECT 9000 + n,
       CONCAT('PERF-PAY-', LPAD(n, 3, '0')),
       9000 + n,
       'MONTHLY',
       '月度会员',
       9.90,
       30,
       'PENDING',
       NULL, NULL, NULL, NOW(), NOW()
FROM perf_seq;

-- 支付幂等专用订单：perf_user_001 的 9999，100 个线程将同时支付该订单。
INSERT INTO membership_order
    (id, order_no, user_id, plan_code, plan_name, amount, duration_days, status,
     valid_from, valid_until, paid_at, created_at, updated_at)
VALUES
    (9999, 'PERF-IDEMPOTENT-0001', 9001, 'MONTHLY', '月度会员', 9.90, 30, 'PENDING',
     NULL, NULL, NULL, NOW(), NOW());

-- 便于日志核对。
SELECT COUNT(*) AS perf_users FROM sys_user WHERE id BETWEEN 9001 AND 9200;
SELECT COUNT(*) AS perf_items FROM item WHERE id BETWEEN 9001 AND 9200 OR id = 9901;
SELECT COUNT(*) AS perf_pending_membership FROM membership_order
WHERE id BETWEEN 9001 AND 9200 OR id = 9999;
