SET NAMES utf8mb4;
-- ============ fitvenue_venue 库 ============
USE `fitvenue_venue`;

-- 场馆表
CREATE TABLE IF NOT EXISTS `t_venue` (
    `id`               BIGINT        NOT NULL AUTO_INCREMENT,
    `name`             VARCHAR(64)   NOT NULL COMMENT '场馆名称',
    `city`             VARCHAR(32)   NOT NULL COMMENT '城市',
    `district`         VARCHAR(32)   DEFAULT NULL COMMENT '区/县',
    `address`          VARCHAR(128)  DEFAULT NULL COMMENT '详细地址',
    `lng`              DECIMAL(10,6) DEFAULT NULL COMMENT '经度',
    `lat`              DECIMAL(10,6) DEFAULT NULL COMMENT '纬度',
    `cover`            VARCHAR(255)  DEFAULT NULL COMMENT '封面图 URL',
    `intro`            VARCHAR(500)  DEFAULT NULL COMMENT '场馆介绍',
    `tags`             VARCHAR(200)  DEFAULT NULL COMMENT '标签，逗号分隔',
    `open_time`        TIME          NOT NULL DEFAULT '06:00:00' COMMENT '营业开始',
    `close_time`       TIME          NOT NULL DEFAULT '22:00:00' COMMENT '营业结束',
    `base_price_cents` BIGINT        NOT NULL DEFAULT 2000 COMMENT '每小时基础价（分）',
    `avg_score`        DECIMAL(3,1)  NOT NULL DEFAULT 0 COMMENT '平均评分',
    `review_count`     INT           NOT NULL DEFAULT 0 COMMENT '评价数',
    `status`           TINYINT       NOT NULL DEFAULT 1 COMMENT '0下架 1上架',
    `created_at`       DATETIME      DEFAULT NULL,
    `updated_at`       DATETIME      DEFAULT NULL,
    `deleted`          TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_city_status` (`city`, `status`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '场馆表';

-- 场地表（一个场馆多个场地，如 1 号羽毛球场）
CREATE TABLE IF NOT EXISTS `t_court` (
    `id`         BIGINT      NOT NULL AUTO_INCREMENT,
    `venue_id`   BIGINT      NOT NULL,
    `name`       VARCHAR(32) NOT NULL COMMENT '场地名称',
    `sport_type` VARCHAR(16) NOT NULL COMMENT 'BADMINTON/BASKETBALL/TENNIS',
    `status`     TINYINT     NOT NULL DEFAULT 1 COMMENT '0停用 1启用',
    `created_at` DATETIME    DEFAULT NULL,
    `updated_at` DATETIME    DEFAULT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_venue` (`venue_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '场地表';

-- 时段库存表（核心：抢场就是对这些行的 CAS 竞争）
CREATE TABLE IF NOT EXISTS `t_time_slot` (
    `id`            BIGINT      NOT NULL AUTO_INCREMENT,
    `court_id`      BIGINT      NOT NULL,
    `venue_id`      BIGINT      NOT NULL,
    `slot_date`     DATE        NOT NULL,
    `start_time`    TIME        NOT NULL,
    `end_time`      TIME        NOT NULL,
    `price_cents`   BIGINT      NOT NULL COMMENT '时段价格（分），动态定价产物',
    `status`        TINYINT     NOT NULL DEFAULT 0 COMMENT '0可约 1锁定(待支付) 2已约 3不可用',
    `lock_order_no` VARCHAR(64) DEFAULT NULL COMMENT '锁定它的订单号',
    `version`       INT         NOT NULL DEFAULT 0,
    `created_at`    DATETIME    DEFAULT NULL,
    `updated_at`    DATETIME    DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_court_date_time` (`court_id`, `slot_date`, `start_time`),
    KEY `idx_venue_date` (`venue_id`, `slot_date`),
    KEY `idx_lock_order` (`lock_order_no`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '时段库存表';

-- 评价表（一单只能评一次）
CREATE TABLE IF NOT EXISTS `t_review` (
    `id`         BIGINT       NOT NULL AUTO_INCREMENT,
    `venue_id`   BIGINT       NOT NULL,
    `user_id`    BIGINT       NOT NULL,
    `order_no`   VARCHAR(64)  NOT NULL,
    `score`      TINYINT      NOT NULL COMMENT '1-5 分',
    `content`    VARCHAR(500) DEFAULT NULL,
    `created_at` DATETIME     DEFAULT NULL,
    `updated_at` DATETIME     DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_no` (`order_no`),
    KEY `idx_venue` (`venue_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '场馆评价';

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

-- ============ 演示数据（杭州 两家场馆 + 4 片场地）============
INSERT INTO `t_venue` (`id`, `name`, `city`, `district`, `address`, `lng`, `lat`, `intro`, `tags`, `open_time`, `close_time`, `base_price_cents`, `status`, `created_at`, `updated_at`, `deleted`)
VALUES (1, '星光羽毛球馆', '杭州', '西湖区', '文三路 100 号', 120.130000, 30.270000, '12 片标准羽毛球场地，防滑运动地板，专业灯光，免费停车。', '羽毛球,灯光,空调,停车位', '06:00:00', '22:00:00', 4000, 1, NOW(), NOW(), 0),
       (2, '活力篮球公园', '杭州', '滨江区', '江南大道 88 号', 120.210000, 30.200000, '室内标准篮球场 2 片，木质地板，配备饮水与更衣室。', '篮球,木质地板,更衣室', '07:00:00', '22:00:00', 6000, 1, NOW(), NOW(), 0);

INSERT INTO `t_court` (`id`, `venue_id`, `name`, `sport_type`, `status`, `created_at`, `updated_at`)
VALUES (1, 1, '1号羽毛球场', 'BADMINTON', 1, NOW(), NOW()),
       (2, 1, '2号羽毛球场', 'BADMINTON', 1, NOW(), NOW()),
       (3, 1, '3号羽毛球场', 'BADMINTON', 1, NOW(), NOW()),
       (4, 2, '1号篮球场', 'BASKETBALL', 1, NOW(), NOW());

-- 演示：为今天起 3 天生成 8:00-12:00 的可约时段（其余由 XXL-Job slotGenerateJob 每日生成未来 14 天）
INSERT INTO `t_time_slot` (`court_id`, `venue_id`, `slot_date`, `start_time`, `end_time`, `price_cents`, `status`, `created_at`, `updated_at`)
SELECT c.id, c.venue_id, CURDATE() + INTERVAL d.DAY DAY,
       MAKETIME(h, 0, 0), MAKETIME(h + 1, 0, 0),
       ROUND(c2.base_price_cents * IF(DAYOFWEEK(CURDATE() + INTERVAL d.DAY DAY) IN (1, 7), 1.2, 1)
             * IF(h BETWEEN 17 AND 21, 1.5, 1) / 100) * 100,
       0, NOW(), NOW()
FROM (SELECT 0 AS DAY UNION SELECT 1 UNION SELECT 2) d
CROSS JOIN (SELECT 8 AS h UNION SELECT 9 UNION SELECT 10 UNION SELECT 11) h
CROSS JOIN t_court c
JOIN t_venue c2 ON c2.id = c.venue_id
WHERE c.status = 1;
