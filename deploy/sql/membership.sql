-- D 域：会员订单与模拟支付
-- 依赖：sys_user.id 由 A 域维护；本表不建立跨模块外键，避免影响模块边界和重建顺序。
-- 状态枚举与接口约定一致：PENDING / PAID / FAILED / CANCELLED。

CREATE TABLE IF NOT EXISTS membership_order (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no VARCHAR(40) NOT NULL COMMENT '会员订单号，业务唯一',
    user_id BIGINT NOT NULL COMMENT '购买用户 ID（USER 或 MERCHANT 角色）',
    plan_code VARCHAR(32) NOT NULL COMMENT '套餐编码，当前仅 MONTHLY（9.90 元/30 天）',
    plan_name VARCHAR(64) NOT NULL COMMENT '套餐名称快照',
    amount DECIMAL(10, 2) NOT NULL COMMENT '模拟支付金额快照，单位元',
    duration_days INT NOT NULL COMMENT '购买后延长会员有效期的天数',
    status VARCHAR(20) NOT NULL COMMENT 'PENDING/PAID/FAILED/CANCELLED',
    valid_from DATETIME NULL COMMENT '本次付费获得的会员有效期开始时间',
    valid_until DATETIME NULL COMMENT '本次付费获得的会员有效期结束时间',
    paid_at DATETIME NULL COMMENT '模拟支付成功时间，会费收入按此时间统计',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_membership_order_no (order_no),
    KEY idx_membership_order_user_created (user_id, created_at),
    KEY idx_membership_order_user_valid_until (user_id, status, valid_until),
    KEY idx_membership_order_status_paid_at (status, paid_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '会员订单（模拟支付）';
