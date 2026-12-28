DROP TABLE IF EXISTS membership_order;

CREATE TABLE membership_order (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no VARCHAR(40) NOT NULL,
    user_id BIGINT NOT NULL,
    plan_code VARCHAR(32) NOT NULL,
    plan_name VARCHAR(64) NOT NULL,
    amount DECIMAL(10, 2) NOT NULL,
    duration_days INT NOT NULL,
    status VARCHAR(20) NOT NULL,
    valid_from DATETIME NULL,
    valid_until DATETIME NULL,
    paid_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_membership_order_no UNIQUE (order_no)
);
