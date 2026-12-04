-- 漂流瓶书评：读者把一句书摘装进瓶子扔进湖里，随机漂到另一位读者手里，对方可以回一句话。
-- status：DRIFTING 在湖上漂 / HELD 被人捞起还没回 / REPLIED 已回信 / HIDDEN 举报过多暂时收起 / REMOVED 管理员下架 / WITHDRAWN 投放者收回
CREATE TABLE IF NOT EXISTS `bottle` (
    `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
    `sender_id` BIGINT NOT NULL COMMENT '投放者',
    `book_id` BIGINT NOT NULL COMMENT '书摘出自哪本书',
    `quote` VARCHAR(400) NOT NULL COMMENT '书摘，最多 120 字',
    `note` VARCHAR(200) NULL COMMENT '投放者的一句话，最多 50 字',
    `status` VARCHAR(16) NOT NULL DEFAULT 'DRIFTING',
    `finder_id` BIGINT NULL COMMENT '捞到瓶子的读者',
    `found_at` DATETIME NULL,
    `reply` VARCHAR(200) NULL COMMENT '捞到的人回的一句话，最多 50 字',
    `reply_at` DATETIME NULL,
    `reply_seen` TINYINT NOT NULL DEFAULT 0 COMMENT '投放者是否看过回信',
    `report_count` INT NOT NULL DEFAULT 0,
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY `idx_bottle_status` (`status`, `create_time`),
    KEY `idx_bottle_sender` (`sender_id`, `create_time`),
    KEY `idx_bottle_finder` (`finder_id`, `found_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='漂流瓶书评';

-- 读者和瓶子的交集：放回湖里（PASS）或举报（REPORT）过的瓶子不会再漂到同一个人手里。
CREATE TABLE IF NOT EXISTS `bottle_touch` (
    `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
    `bottle_id` BIGINT NOT NULL,
    `user_id` BIGINT NOT NULL,
    `kind` VARCHAR(16) NOT NULL COMMENT 'PASS 放回 / REPORT 举报 / GONE 没回自己漂走或回信被删',
    `reason` VARCHAR(200) NULL COMMENT '举报理由',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_bottle_touch` (`bottle_id`, `user_id`),
    KEY `idx_bottle_touch_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='放回与举报记录';

-- 湖畔成就徽章：达成后记下来，之后书被删、书评被删也不会收回。
CREATE TABLE IF NOT EXISTS `badge_award` (
    `user_id` BIGINT NOT NULL,
    `badge` VARCHAR(32) NOT NULL,
    `earned_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    `seen` TINYINT NOT NULL DEFAULT 0 COMMENT '读者是否在徽章墙上看过',
    PRIMARY KEY (`user_id`, `badge`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='湖畔成就徽章';
