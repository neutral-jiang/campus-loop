-- campus-loop 数据库结构设计 v0.1（实现对齐修订）
-- 本文件镜像 PR #21 的实现基线 deploy/sql/001_schema.sql；两者不一致时以实现基线为准。
-- MySQL 8.x / InnoDB / utf8mb4；共 11 张基线表（不含 user_membership、carbon_factor）。
-- 会员资格由 membership_order.status=PAID 且 valid_until > 当前时间推导；续费与并发见最小开工契约 §5.4。
-- 执行方式（从仓库根目录；PowerShell 用 cmd /c）：cmd /c "mysql -uroot -p < deploy\sql\001_schema.sql"，再执行 cmd /c "mysql -uroot -p campus_loop < deploy\sql\002_seed.sql"。

-- Campus Loop 数据库基线（v0.1）
-- 约定：MySQL 8.x、utf8mb4、表名小写单数、主键 BIGINT AUTO_INCREMENT。
-- 本文件由公共层维护；各业务域新增或调整字段时必须先修改本文件，再同步实体与接口。
-- 主键（PK）在全系统唯一，不跨模块建外键，避免各域独立建表和测试时的顺序耦合。

CREATE DATABASE IF NOT EXISTS campus_loop
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE campus_loop;

-- A 域：账户、角色、商家档案
CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL COMMENT '登录用户名',
    password_hash VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码哈希，禁止存明文',
    nickname VARCHAR(50) NOT NULL COMMENT '展示昵称',
    role VARCHAR(20) NOT NULL DEFAULT 'USER' COMMENT 'USER/MERCHANT/ADMIN',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DISABLED',
    avatar_url VARCHAR(255) NULL COMMENT '头像相对地址',
    email VARCHAR(100) NULL,
    phone VARCHAR(30) NULL,
    reputation_score INT NOT NULL DEFAULT 100 COMMENT '信誉分，由评价域计算后回写展示字段',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_sys_user_username (username),
    KEY idx_sys_user_role_status (role, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户（普通用户/商家/管理员）';

CREATE TABLE IF NOT EXISTS merchant_profile (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '对应 sys_user.id',
    shop_name VARCHAR(80) NOT NULL COMMENT '店铺/摊位名称',
    description VARCHAR(500) NULL,
    logo_url VARCHAR(255) NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DISABLED',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_merchant_profile_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商家资料';

-- A 域：公告与站内新闻
CREATE TABLE IF NOT EXISTS announcement (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(120) NOT NULL,
    summary VARCHAR(300) NULL,
    content MEDIUMTEXT NOT NULL COMMENT '公告/新闻正文',
    type VARCHAR(20) NOT NULL DEFAULT 'ANNOUNCEMENT' COMMENT 'ANNOUNCEMENT/NEWS',
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PUBLISHED',
    author_id BIGINT NOT NULL COMMENT '发布管理员 ID',
    published_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_announcement_status_published (status, published_at),
    KEY idx_announcement_type (type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '公告与站内新闻';

-- B 域：商品分类、商品、图片、评价
CREATE TABLE IF NOT EXISTS item_category (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    icon VARCHAR(100) NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_item_category_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品分类';

CREATE TABLE IF NOT EXISTS item (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    seller_id BIGINT NOT NULL COMMENT '发布商家/用户 ID',
    category_id BIGINT NULL COMMENT '商品分类 ID',
    title VARCHAR(120) NOT NULL,
    summary VARCHAR(300) NULL COMMENT '列表摘要',
    description MEDIUMTEXT NOT NULL COMMENT '详情富文本（展示前需过滤脚本）',
    price DECIMAL(10, 2) NOT NULL COMMENT '售价（元）',
    condition_level VARCHAR(20) NOT NULL DEFAULT 'GOOD' COMMENT 'NEW/LIKE_NEW/GOOD/FAIR',
    status VARCHAR(20) NOT NULL DEFAULT 'ON_SALE' COMMENT 'ON_SALE/LOCKED/SOLD/OFF_SHELF',
    view_count INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_item_seller_status (seller_id, status),
    KEY idx_item_category_status (category_id, status),
    KEY idx_item_status_created (status, created_at),
    KEY idx_item_title (title)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '二手商品';

CREATE TABLE IF NOT EXISTS item_image (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    item_id BIGINT NOT NULL,
    image_url VARCHAR(255) NOT NULL COMMENT '上传后的相对 URL',
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_item_image_item (item_id, sort_order)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品图片';

CREATE TABLE IF NOT EXISTS review (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL COMMENT '已完成交易订单 ID',
    item_id BIGINT NOT NULL,
    reviewer_id BIGINT NOT NULL COMMENT '买家/评价人 ID',
    seller_id BIGINT NOT NULL COMMENT '被评价商家 ID',
    rating TINYINT NOT NULL COMMENT '1-5 星',
    content VARCHAR(1000) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_review_order (order_id),
    KEY idx_review_seller (seller_id, created_at),
    KEY idx_review_item (item_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订单评价';

-- C 域：会话、站内信、交易订单
CREATE TABLE IF NOT EXISTS conversation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    item_id BIGINT NULL COMMENT '关联商品；订单会话可关联商品',
    buyer_id BIGINT NOT NULL,
    seller_id BIGINT NOT NULL,
    last_message VARCHAR(500) NULL,
    last_message_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_conversation_item_buyer (item_id, buyer_id),
    KEY idx_conversation_buyer (buyer_id, updated_at),
    KEY idx_conversation_seller (seller_id, updated_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '买卖双方会话';

CREATE TABLE IF NOT EXISTS message (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    sender_id BIGINT NOT NULL,
    receiver_id BIGINT NOT NULL,
    content TEXT NOT NULL COMMENT '纯文本站内信内容',
    is_read TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_message_conversation_created (conversation_id, created_at),
    KEY idx_message_receiver_unread (receiver_id, is_read)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '站内信消息';

CREATE TABLE IF NOT EXISTS trade_order (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no VARCHAR(40) NOT NULL COMMENT '交易订单号',
    item_id BIGINT NOT NULL,
    buyer_id BIGINT NOT NULL,
    seller_id BIGINT NOT NULL,
    price DECIMAL(10, 2) NOT NULL COMMENT '下单时商品价格快照',
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_CONFIRM' COMMENT 'PENDING_CONFIRM/CONFIRMED/COMPLETED/REJECTED/CANCELLED',
    buyer_remark VARCHAR(255) NULL,
    reject_reason VARCHAR(255) NULL,
    confirmed_at DATETIME NULL,
    completed_at DATETIME NULL,
    cancelled_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_trade_order_no (order_no),
    KEY idx_trade_order_item_status (item_id, status),
    KEY idx_trade_order_buyer (buyer_id, created_at),
    KEY idx_trade_order_seller (seller_id, created_at),
    KEY idx_trade_order_status_completed (status, completed_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '交易订单';

-- D 域：会员订单与模拟支付
-- 与 deploy/sql/membership.sql 保持一致；该文件供 D 域单独迁移使用。
CREATE TABLE IF NOT EXISTS membership_order (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no VARCHAR(40) NOT NULL COMMENT '会员订单号，业务唯一',
    user_id BIGINT NOT NULL COMMENT '购买用户 ID（对应 sys_user.id）',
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
