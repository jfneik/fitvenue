SET NAMES utf8mb4;
-- ============ fitvenue_order 库 ============
USE `fitvenue_order`;

-- 订单主表
CREATE TABLE IF NOT EXISTS `t_order` (
    `id`                   BIGINT      NOT NULL COMMENT '雪花 ID',
    `order_no`             VARCHAR(64) NOT NULL COMMENT '订单号 = FV+雪花ID',
    `user_id`              BIGINT      NOT NULL,
    `venue_id`             BIGINT      NOT NULL,
    `venue_name`           VARCHAR(64) DEFAULT NULL COMMENT '场馆名称快照',
    `type`                 TINYINT     NOT NULL DEFAULT 1 COMMENT '1直订 2拼场',
    `group_id`             BIGINT      DEFAULT NULL COMMENT '拼场团ID',
    `status`               TINYINT     NOT NULL DEFAULT 1 COMMENT '1待支付 2已支付 3已完成 4已取消 5已退款',
    `total_amount_cents`   BIGINT      NOT NULL DEFAULT 0 COMMENT '整包总价（分）',
    `discount_amount_cents` BIGINT     NOT NULL DEFAULT 0 COMMENT '优惠金额（分）',
    `pay_amount_cents`     BIGINT      NOT NULL DEFAULT 0 COMMENT '个人应付（分，拼场为 AA 份额）',
    `coupon_id`            BIGINT      DEFAULT NULL COMMENT '使用的用户券 ID',
    `slot_count`           INT         NOT NULL DEFAULT 0,
    `slot_date`            DATE        DEFAULT NULL,
    `start_time`           TIME        DEFAULT NULL,
    `end_time`             TIME        DEFAULT NULL,
    `pay_timeout_at`       DATETIME    DEFAULT NULL COMMENT '支付截止时间',
    `paid_at`              DATETIME    DEFAULT NULL,
    `completed_at`         DATETIME    DEFAULT NULL,
    `created_at`           DATETIME    DEFAULT NULL,
    `updated_at`           DATETIME    DEFAULT NULL,
    `deleted`              TINYINT     NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_no` (`order_no`),
    KEY `idx_user` (`user_id`),
    KEY `idx_status_timeout` (`status`, `pay_timeout_at`),
    KEY `idx_venue_status` (`venue_id`, `status`),
    KEY `idx_group` (`group_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '预约订单';

-- 订单明细（一行一个时段）
CREATE TABLE IF NOT EXISTS `t_order_item` (
    `id`         BIGINT      NOT NULL AUTO_INCREMENT,
    `order_no`   VARCHAR(64) NOT NULL,
    `slot_id`    BIGINT      NOT NULL,
    `court_id`   BIGINT      NOT NULL,
    `court_name` VARCHAR(32) DEFAULT NULL,
    `slot_date`  DATE        NOT NULL,
    `start_time` TIME        NOT NULL,
    `end_time`   TIME        NOT NULL,
    `price_cents` BIGINT     NOT NULL,
    `created_at` DATETIME    DEFAULT NULL,
    `updated_at` DATETIME    DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_order` (`order_no`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订单明细';

-- 拼场团
CREATE TABLE IF NOT EXISTS `t_booking_group` (
    `id`              BIGINT      NOT NULL COMMENT '雪花 ID，即对外团号',
    `initiator_id`    BIGINT      NOT NULL,
    `venue_id`        BIGINT      NOT NULL,
    `venue_name`      VARCHAR(64) DEFAULT NULL COMMENT '场馆名称快照',
    `court_id`        BIGINT      DEFAULT NULL,
    `slot_date`       DATE        NOT NULL,
    `start_time`      TIME        NOT NULL,
    `end_time`        TIME        NOT NULL,
    `title`           VARCHAR(64) DEFAULT NULL,
    `note`            VARCHAR(200) DEFAULT NULL,
    `need_num`        INT         NOT NULL COMMENT '成团人数（含发起人）',
    `joined_num`      INT         NOT NULL DEFAULT 0 COMMENT '已支付人数',
    `expire_at`       DATETIME    NOT NULL COMMENT '招募截止',
    `status`          TINYINT     NOT NULL DEFAULT 0 COMMENT '0招募中 1已成团 2已失败 3已取消',
    `related_order_no` VARCHAR(64) NOT NULL COMMENT '团主订单号（时段由其锁定）',
    `created_at`      DATETIME    DEFAULT NULL,
    `updated_at`      DATETIME    DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_status_expire` (`status`, `expire_at`),
    KEY `idx_related_order` (`related_order_no`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '拼场团';

-- 拼场团成员（唯一键防止同一用户重复加入）
CREATE TABLE IF NOT EXISTS `t_group_member` (
    `id`         BIGINT      NOT NULL AUTO_INCREMENT,
    `group_id`   BIGINT      NOT NULL,
    `user_id`    BIGINT      NOT NULL,
    `order_no`   VARCHAR(64) NOT NULL,
    `status`     TINYINT     NOT NULL DEFAULT 1 COMMENT '1已支付 2已退款',
    `joined_at`  DATETIME    DEFAULT NULL,
    `created_at` DATETIME    DEFAULT NULL,
    `updated_at` DATETIME    DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_group_user` (`group_id`, `user_id`),
    KEY `idx_order` (`order_no`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '拼场团成员';

-- 优惠券模板
CREATE TABLE IF NOT EXISTS `t_coupon_template` (
    `id`             BIGINT      NOT NULL AUTO_INCREMENT,
    `title`          VARCHAR(64) NOT NULL,
    `type`           TINYINT     NOT NULL COMMENT '1满减 2折扣',
    `threshold_cents` BIGINT     NOT NULL DEFAULT 0 COMMENT '门槛（分），折扣券为 0',
    `discount_cents` BIGINT      NOT NULL DEFAULT 0 COMMENT '满减金额（分），折扣券为 0',
    `discount_rate`  INT         NOT NULL DEFAULT 0 COMMENT '折扣率整数（85=8.5折），满减券为 0',
    `total_stock`    INT         NOT NULL DEFAULT 0,
    `remain_stock`   INT         NOT NULL DEFAULT 0,
    `per_user_limit` INT         NOT NULL DEFAULT 1,
    `start_time`     DATETIME    NOT NULL,
    `end_time`       DATETIME    NOT NULL,
    `status`         TINYINT     NOT NULL DEFAULT 1 COMMENT '0下线 1上线',
    `created_at`     DATETIME    DEFAULT NULL,
    `updated_at`     DATETIME    DEFAULT NULL,
    `deleted`        TINYINT     NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '优惠券模板';

-- 用户券（唯一键：秒杀防重的最终兜底）
CREATE TABLE IF NOT EXISTS `t_user_coupon` (
    `id`            BIGINT      NOT NULL AUTO_INCREMENT,
    `template_id`   BIGINT      NOT NULL,
    `user_id`       BIGINT      NOT NULL,
    `status`        TINYINT     NOT NULL DEFAULT 0 COMMENT '0未使用 1已使用 2已过期 3已锁定',
    `used_order_no` VARCHAR(64) DEFAULT NULL,
    `received_at`   DATETIME    DEFAULT NULL,
    `used_at`       DATETIME    DEFAULT NULL,
    `created_at`    DATETIME    DEFAULT NULL,
    `updated_at`    DATETIME    DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_template_user` (`template_id`, `user_id`),
    KEY `idx_user_status` (`user_id`, `status`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户优惠券';

-- 支付/退款流水（模拟支付，留痕对账）
CREATE TABLE IF NOT EXISTS `t_payment_record` (
    `id`           BIGINT      NOT NULL AUTO_INCREMENT,
    `payment_no`   VARCHAR(64) NOT NULL,
    `order_no`     VARCHAR(64) NOT NULL,
    `user_id`      BIGINT      NOT NULL,
    `amount_cents` BIGINT      NOT NULL,
    `type`         TINYINT     NOT NULL COMMENT '1支付 2退款',
    `status`       TINYINT     NOT NULL DEFAULT 1 COMMENT '1成功',
    `channel`      VARCHAR(16) NOT NULL DEFAULT 'MOCK',
    `created_at`   DATETIME    DEFAULT NULL,
    `updated_at`   DATETIME    DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payment_no` (`payment_no`),
    KEY `idx_order` (`order_no`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '支付流水';

-- Seata AT undo_log
CREATE TABLE IF NOT EXISTS `undo_log` (
    `branch_id`     BIGINT       NOT NULL COMMENT 'branch transaction id',
    `xid`           VARCHAR(128) NOT NULL COMMENT 'global transaction id',
    `context`      VARCHAR(128) NULL COMMENT 'undo_log context,id such as applicationContext',
    `rollback_info` LONGBLOB     NOT NULL COMMENT 'rollback info',
    `log_status`    INT          NOT NULL COMMENT '0:normal status,1:defense status',
    `log_created`   DATETIME(6)  NOT NULL COMMENT 'create datetime',
    `log_modified`  DATETIME(6)  NOT NULL COMMENT 'modify datetime',
    UNIQUE KEY `ux_undo_log` (`xid`, `branch_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'AT transaction mode undo table';

-- 演示优惠券（7 天有效，供领券秒杀演示）
INSERT INTO `t_coupon_template` (`title`, `type`, `threshold_cents`, `discount_cents`, `discount_rate`, `total_stock`, `remain_stock`, `per_user_limit`, `start_time`, `end_time`, `status`, `created_at`, `updated_at`, `deleted`)
VALUES ('满 50 减 10 元', 1, 5000, 1000, 0, 100, 100, 1, NOW() - INTERVAL 1 DAY, NOW() + INTERVAL 7 DAY, 1, NOW(), NOW(), 0),
       ('全场 8.5 折', 2, 0, 0, 85, 50, 50, 1, NOW() - INTERVAL 1 DAY, NOW() + INTERVAL 7 DAY, 1, NOW(), NOW(), 0),
       ('满 200 减 30 元', 1, 20000, 3000, 0, 200, 200, 1, NOW() - INTERVAL 1 DAY, NOW() + INTERVAL 7 DAY, 1, NOW(), NOW(), 0);
