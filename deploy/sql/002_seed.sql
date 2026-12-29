-- Campus Loop 演示数据（可重复执行：固定主键；分类使用 UPSERT 以兼容旧版 4 类数据）
-- 演示账号密码统一为 Campus@123（BCrypt 哈希，仅用于本地开发与演示）。
-- 覆盖 ADMIN/MERCHANT/USER 三种角色、在售/锁定/已售商品、待确认/已完成/已取消订单、
-- 已支付/待支付会员订单，不含真实个人隐私和真实支付信息。

USE campus_loop;

INSERT IGNORE INTO sys_user
    (id, username, password_hash, nickname, role, status, email, reputation_score, created_at, updated_at)
VALUES
    (1, 'admin', '$2a$10$vbzeuxL3ekZ0gVLYqQsHZOWBOIxyO4CVmo9/CAmb2fzhTRd7q7Emu', '管理员', 'ADMIN', 'ACTIVE', 'admin@demo.local', 100, '2026-12-20 09:00:00', '2026-12-20 09:00:00'),
    (2, 'merchant_demo', '$2a$10$KCsscXwJ42iXf05lDg/jIeFQ28L4yXHzQdkEdZmR93AoxyUn47y.u', '回收驿站', 'MERCHANT', 'ACTIVE', 'merchant@demo.local', 100, '2026-12-20 09:05:00', '2026-12-20 09:05:00'),
    (3, 'student_demo', '$2a$10$D4jGYbFZWhsZTKMtxa79mOkT7zZ2OhDA/9Oarm4xGGrQkhXHtEIf6', '同学甲', 'USER', 'ACTIVE', 'student@demo.local', 100, '2026-12-20 09:10:00', '2026-12-20 09:10:00'),
    (4, 'student_buyer', '$2a$10$.LowN8rOBvBHtbpKJTYRz.IVsRh1LGEbvKnPEN52puogyg5rC930i', '同学乙', 'USER', 'ACTIVE', 'buyer@demo.local', 100, '2026-12-20 09:15:00', '2026-12-20 09:15:00');

INSERT IGNORE INTO merchant_profile
    (id, user_id, shop_name, description, status, created_at, updated_at)
VALUES
    (1, 2, '回收驿站', '校园内的二手书与数码回收摊位（演示数据）', 'ACTIVE', '2026-12-20 09:05:00', '2026-12-20 09:05:00');

-- 固定 6 个分类，主键与前端筛选选项保持一致。使用 UPSERT，避免旧库中的 4 类种子无法更新。
INSERT INTO item_category
    (id, name, sort_order, created_at, updated_at)
VALUES
    (1, '图书教材', 10, '2026-12-20 09:20:00', '2026-12-20 09:20:00'),
    (2, '数码电子', 20, '2026-12-20 09:20:00', '2026-12-20 09:20:00'),
    (3, '服饰鞋包', 30, '2026-12-20 09:20:00', '2026-12-20 09:20:00'),
    (4, '生活用品', 40, '2026-12-20 09:20:00', '2026-12-20 09:20:00'),
    (5, '运动户外', 50, '2026-12-20 09:20:00', '2026-12-20 09:20:00'),
    (6, '其他', 60, '2026-12-20 09:20:00', '2026-12-20 09:20:00') AS new_category
ON DUPLICATE KEY UPDATE
    name = new_category.name,
    sort_order = new_category.sort_order;

INSERT IGNORE INTO item
    (id, seller_id, category_id, title, summary, description, price, condition_level, status, view_count, created_at, updated_at)
VALUES
    (1, 2, 1, '高等数学（第七版）上下册', '少量笔记，适合复习使用（演示数据）', '<p>教材为二手，含少量笔记，按现有成色出售（演示数据）。</p>', 25.00, 'GOOD', 'LOCKED', 36, '2026-12-21 10:00:00', '2026-12-21 10:00:00'),
    (2, 2, 2, '二手机械键盘', '青轴，功能正常（演示数据）', '<p>键盘功能正常，键帽有使用痕迹（演示数据）。</p>', 89.00, 'GOOD', 'ON_SALE', 58, '2026-12-21 10:10:00', '2026-12-21 10:10:00'),
    (3, 2, 4, '宿舍小台灯', '三档调光，已售出（演示数据）', '<p>小台灯已线下交易完成（演示数据）。</p>', 18.00, 'LIKE_NEW', 'SOLD', 42, '2026-12-21 10:20:00', '2026-12-23 16:00:00');

-- 旧版种子把“宿舍小台灯”归在 3=生活用品；6 类方案中生活用品为 4。条件更新保证重复执行幂等。
UPDATE item SET category_id = 4, updated_at = '2026-12-20 09:20:00' WHERE id = 3 AND category_id = 3;

INSERT IGNORE INTO trade_order
    (id, order_no, item_id, buyer_id, seller_id, price, status, buyer_remark, confirmed_at, completed_at, cancelled_at, created_at, updated_at)
VALUES
    (1, 'TO20261221000001', 3, 3, 2, 18.00, 'COMPLETED', '晚上食堂门口交易（演示数据）', '2026-12-22 09:00:00', '2026-12-23 16:00:00', NULL, '2026-12-21 18:00:00', '2026-12-23 16:00:00'),
    (2, 'TO20261224000002', 1, 4, 2, 25.00, 'PENDING_CONFIRM', '希望周末交易（演示数据）', NULL, NULL, NULL, '2026-12-24 11:00:00', '2026-12-24 11:00:00'),
    (3, 'TO20261224000003', 2, 3, 2, 89.00, 'CANCELLED', '行程变化（演示数据）', NULL, NULL, '2026-12-24 15:00:00', '2026-12-24 13:00:00', '2026-12-24 15:00:00');

INSERT IGNORE INTO review
    (id, order_id, item_id, reviewer_id, seller_id, rating, content, created_at, updated_at)
VALUES
    (1, 1, 3, 3, 2, 5, '台灯成色与描述一致，交易顺利（演示数据）。', '2026-12-23 18:00:00', '2026-12-23 18:00:00');

INSERT IGNORE INTO conversation
    (id, item_id, buyer_id, seller_id, last_message, last_message_at, created_at, updated_at)
VALUES
    (1, 1, 4, 2, '请问周末可以交易吗？（演示数据）', '2026-12-24 11:05:00', '2026-12-24 10:50:00', '2026-12-24 11:05:00');

INSERT IGNORE INTO message
    (id, conversation_id, sender_id, receiver_id, content, is_read, created_at)
VALUES
    (1, 1, 4, 2, '请问周末可以交易吗？（演示数据）', 0, '2026-12-24 10:50:00'),
    (2, 1, 2, 4, '可以，周六下午方便（演示数据）。', 1, '2026-12-24 11:05:00');

INSERT IGNORE INTO announcement
    (id, title, summary, content, type, status, author_id, published_at, created_at, updated_at)
VALUES
    (1, '校园循环集市本周开放', '本周六在图书馆前广场开放线下交易（演示数据）', '本周六 14:00 在图书馆前广场设置校园循环集市，欢迎同学参与（演示数据）。', 'NEWS', 'PUBLISHED', 1, '2026-12-26 09:00:00', '2026-12-26 08:30:00', '2026-12-26 09:00:00'),
    (2, '交易安全提示', '请在校内公共区域完成线下交易（演示数据）', '请在校内公共区域完成线下交易，不点击陌生链接、不向陌生账户转账（演示数据）。', 'ANNOUNCEMENT', 'PUBLISHED', 1, '2026-12-27 08:00:00', '2026-12-27 07:30:00', '2026-12-27 08:00:00');

INSERT IGNORE INTO membership_order
    (id, order_no, user_id, plan_code, plan_name, amount, duration_days, status, valid_from, valid_until, paid_at, created_at, updated_at)
VALUES
    (1, 'MO20261220000001', 3, 'MONTHLY', '月度会员', 9.90, 30, 'PAID', '2026-12-20 10:00:00', '2027-01-19 10:00:00', '2026-12-20 10:00:00', '2026-12-20 09:55:00', '2026-12-20 10:00:00'),
    (2, 'MO20261228000002', 4, 'MONTHLY', '月度会员', 9.90, 30, 'PENDING', NULL, NULL, NULL, '2026-12-28 09:00:00', '2026-12-28 09:00:00');
