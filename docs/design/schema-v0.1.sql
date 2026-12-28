-- campus-loop 数据库结构设计草案 v0.1
-- MySQL 8.4 / InnoDB / utf8mb4
-- 本文件是设计稿，不是已部署数据库快照。执行前请确认目标库为空的 campus_loop。

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS campus_loop
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;
USE campus_loop;

CREATE TABLE sys_user (
  id BIGINT NOT NULL AUTO_INCREMENT,
  username VARCHAR(20) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  nickname VARCHAR(30) NOT NULL,
  role VARCHAR(16) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_user_username (username),
  KEY idx_sys_user_role_status (role, status),
  CONSTRAINT chk_sys_user_role CHECK (role IN ('USER', 'MERCHANT', 'ADMIN')),
  CONSTRAINT chk_sys_user_status CHECK (status IN ('ENABLED', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE merchant_profile (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  shop_name VARCHAR(50) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_merchant_profile_user (user_id),
  CONSTRAINT fk_merchant_profile_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE announcement (
  id BIGINT NOT NULL AUTO_INCREMENT,
  title VARCHAR(100) NOT NULL,
  content TEXT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
  publisher_id BIGINT NOT NULL,
  published_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_announcement_status_published (status, published_at),
  CONSTRAINT fk_announcement_publisher FOREIGN KEY (publisher_id) REFERENCES sys_user (id),
  CONSTRAINT chk_announcement_status CHECK (status IN ('DRAFT', 'PUBLISHED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE category (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(30) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_category_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE item (
  id BIGINT NOT NULL AUTO_INCREMENT,
  seller_id BIGINT NOT NULL,
  category_id BIGINT NOT NULL,
  title VARCHAR(80) NOT NULL,
  description_html MEDIUMTEXT NOT NULL,
  price DECIMAL(10,2) NOT NULL,
  status VARCHAR(16) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_item_status_category (status, category_id, created_at),
  KEY idx_item_seller_status (seller_id, status),
  KEY idx_item_category (category_id),
  CONSTRAINT fk_item_seller FOREIGN KEY (seller_id) REFERENCES sys_user (id),
  CONSTRAINT fk_item_category FOREIGN KEY (category_id) REFERENCES category (id),
  CONSTRAINT chk_item_status CHECK (status IN ('ON_SALE', 'OFF_SHELF', 'LOCKED', 'SOLD')),
  CONSTRAINT chk_item_price CHECK (price > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE item_image (
  id BIGINT NOT NULL AUTO_INCREMENT,
  item_id BIGINT NOT NULL,
  url VARCHAR(255) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_item_image_sort (item_id, sort_order),
  KEY idx_item_image_item (item_id),
  CONSTRAINT fk_item_image_item FOREIGN KEY (item_id) REFERENCES item (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE conversation (
  id BIGINT NOT NULL AUTO_INCREMENT,
  item_id BIGINT NOT NULL,
  buyer_id BIGINT NOT NULL,
  seller_id BIGINT NOT NULL,
  last_message_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_conversation_item_buyer (item_id, buyer_id),
  KEY idx_conversation_buyer_last (buyer_id, last_message_at),
  KEY idx_conversation_seller_last (seller_id, last_message_at),
  CONSTRAINT fk_conversation_item FOREIGN KEY (item_id) REFERENCES item (id),
  CONSTRAINT fk_conversation_buyer FOREIGN KEY (buyer_id) REFERENCES sys_user (id),
  CONSTRAINT fk_conversation_seller FOREIGN KEY (seller_id) REFERENCES sys_user (id),
  CONSTRAINT chk_conversation_participants CHECK (buyer_id <> seller_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE message (
  id BIGINT NOT NULL AUTO_INCREMENT,
  conversation_id BIGINT NOT NULL,
  sender_id BIGINT NOT NULL,
  content VARCHAR(1000) NOT NULL,
  read_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_message_conversation_created (conversation_id, created_at, id),
  KEY idx_message_sender (sender_id),
  CONSTRAINT fk_message_conversation FOREIGN KEY (conversation_id) REFERENCES conversation (id) ON DELETE CASCADE,
  CONSTRAINT fk_message_sender FOREIGN KEY (sender_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE trade_order (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_no VARCHAR(40) NOT NULL,
  buyer_id BIGINT NOT NULL,
  seller_id BIGINT NOT NULL,
  item_id BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL,
  item_title VARCHAR(80) NOT NULL,
  item_price DECIMAL(10,2) NOT NULL,
  item_image_url VARCHAR(255) NULL,
  category_id BIGINT NOT NULL,
  category_name VARCHAR(30) NOT NULL,
  total_amount DECIMAL(10,2) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  confirmed_at DATETIME NULL,
  completed_at DATETIME NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_trade_order_no (order_no),
  KEY idx_trade_order_buyer_status (buyer_id, status, created_at),
  KEY idx_trade_order_seller_status (seller_id, status, created_at),
  KEY idx_trade_order_item_status (item_id, status),
  KEY idx_trade_order_completed (status, completed_at),
  CONSTRAINT fk_trade_order_buyer FOREIGN KEY (buyer_id) REFERENCES sys_user (id),
  CONSTRAINT fk_trade_order_seller FOREIGN KEY (seller_id) REFERENCES sys_user (id),
  CONSTRAINT fk_trade_order_item FOREIGN KEY (item_id) REFERENCES item (id),
  CONSTRAINT chk_trade_order_status CHECK (status IN ('PENDING_CONFIRM', 'CONFIRMED', 'COMPLETED', 'REJECTED', 'CANCELLED')),
  CONSTRAINT chk_trade_order_amount CHECK (total_amount > 0),
  CONSTRAINT chk_trade_order_participants CHECK (buyer_id <> seller_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE membership_order (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_no VARCHAR(40) NOT NULL,
  user_id BIGINT NOT NULL,
  amount DECIMAL(10,2) NOT NULL,
  status VARCHAR(16) NOT NULL,
  paid_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_membership_order_no (order_no),
  KEY idx_membership_order_user_status (user_id, status, created_at),
  KEY idx_membership_order_paid (status, paid_at),
  CONSTRAINT fk_membership_order_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
  CONSTRAINT chk_membership_order_status CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'CANCELLED')),
  CONSTRAINT chk_membership_order_amount CHECK (amount > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE user_membership (
  user_id BIGINT NOT NULL,
  expire_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id),
  KEY idx_user_membership_expire (expire_at),
  CONSTRAINT fk_user_membership_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE review (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_id BIGINT NOT NULL,
  buyer_id BIGINT NOT NULL,
  seller_id BIGINT NOT NULL,
  item_id BIGINT NOT NULL,
  rating TINYINT NOT NULL,
  content VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_review_order (order_id),
  KEY idx_review_seller_created (seller_id, created_at),
  KEY idx_review_item_created (item_id, created_at),
  CONSTRAINT fk_review_order FOREIGN KEY (order_id) REFERENCES trade_order (id),
  CONSTRAINT fk_review_buyer FOREIGN KEY (buyer_id) REFERENCES sys_user (id),
  CONSTRAINT fk_review_seller FOREIGN KEY (seller_id) REFERENCES sys_user (id),
  CONSTRAINT fk_review_item FOREIGN KEY (item_id) REFERENCES item (id),
  CONSTRAINT chk_review_rating CHECK (rating BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE carbon_factor (
  id BIGINT NOT NULL AUTO_INCREMENT,
  category_id BIGINT NOT NULL,
  factor_kg DECIMAL(10,2) NOT NULL,
  remark VARCHAR(255) NULL,
  version VARCHAR(20) NOT NULL DEFAULT 'v0.1',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_carbon_factor_category (category_id),
  CONSTRAINT fk_carbon_factor_category FOREIGN KEY (category_id) REFERENCES category (id),
  CONSTRAINT chk_carbon_factor_value CHECK (factor_kg >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 固定 6 个分类；碳排系数为课程演示值，不是官方数据。
INSERT INTO category (id, name, sort_order) VALUES
  (1, '图书教材', 1),
  (2, '数码电子', 2),
  (3, '服饰鞋包', 3),
  (4, '生活用品', 4),
  (5, '运动户外', 5),
  (6, '其他', 6);

INSERT INTO carbon_factor (category_id, factor_kg, remark, version) VALUES
  (1, 1.20, '课程演示系数：图书教材', 'v0.1'),
  (2, 8.00, '课程演示系数：数码电子', 'v0.1'),
  (3, 3.00, '课程演示系数：服饰鞋包', 'v0.1'),
  (4, 1.50, '课程演示系数：生活用品', 'v0.1'),
  (5, 2.00, '课程演示系数：运动户外', 'v0.1'),
  (6, 0.50, '课程演示系数：其他', 'v0.1');
