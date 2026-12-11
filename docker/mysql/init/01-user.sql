SET NAMES utf8mb4;
-- ============ fitvenue_user 库 ============
USE `fitvenue_user`;

-- 用户表
CREATE TABLE IF NOT EXISTS `t_user` (
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `username`     VARCHAR(32)  NOT NULL COMMENT '登录名',
    `password`     VARCHAR(64)  NOT NULL COMMENT 'BCrypt 密文',
    `nickname`     VARCHAR(32)  DEFAULT NULL COMMENT '昵称',
    `phone`        VARCHAR(16)  DEFAULT NULL COMMENT '手机号',
    `avatar`       VARCHAR(255) DEFAULT NULL COMMENT '头像 URL',
    `gender`       TINYINT      NOT NULL DEFAULT 0 COMMENT '0未知 1男 2女',
    `role`         VARCHAR(16)  NOT NULL DEFAULT 'USER' COMMENT 'USER/ADMIN',
    `credit_score` INT          NOT NULL DEFAULT 100 COMMENT '信用分 0-200',
    `status`       TINYINT      NOT NULL DEFAULT 1 COMMENT '0禁用 1正常',
    `created_at`   DATETIME     DEFAULT NULL,
    `updated_at`   DATETIME     DEFAULT NULL,
    `deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    KEY `idx_phone` (`phone`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户表';

-- 运动打卡记录（日历/连续天数计算以 Redis BitMap 为主，此表留痕兜底）
CREATE TABLE IF NOT EXISTS `t_checkin` (
    `id`           BIGINT   NOT NULL AUTO_INCREMENT,
    `user_id`      BIGINT   NOT NULL,
    `checkin_date` DATE     NOT NULL,
    `venue_id`     BIGINT   DEFAULT NULL COMMENT '关联场馆，可空',
    `created_at`   DATETIME DEFAULT NULL,
    `updated_at`   DATETIME DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_date` (`user_id`, `checkin_date`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '运动打卡记录';

-- Seata AT 模式 undo_log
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

-- 演示账号：admin/123456（管理员）、demo/123456（普通用户）。BCrypt 密文对应明文 123456（由 BcryptHashGeneratorTest 生成并校验）
INSERT INTO `t_user` (`username`, `password`, `nickname`, `phone`, `gender`, `role`, `credit_score`, `status`, `created_at`, `updated_at`, `deleted`)
VALUES ('admin', '$2a$10$mPTAZ4AzrZiKLwfTKasnEuB8syCVwd6S6MQkswPOm1Kid4lAKYLsC', '管理员', '13800000001', 0, 'ADMIN', 100, 1, NOW(), NOW(), 0),
       ('demo',  '$2a$10$mPTAZ4AzrZiKLwfTKasnEuB8syCVwd6S6MQkswPOm1Kid4lAKYLsC', '演示用户', '13800000002', 1, 'USER', 100, 1, NOW(), NOW(), 0);
