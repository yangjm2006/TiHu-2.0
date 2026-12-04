-- 鹈鹕伙伴：每位读者一只，记录名字和正戴着的配饰。成长阶段和解锁条件由读书记录实时算出，不在这里存。
CREATE TABLE IF NOT EXISTS `pelican` (
    `user_id` BIGINT PRIMARY KEY COMMENT '读者ID',
    `name` VARCHAR(16) NULL COMMENT '读者起的名字，空表示默认的「小鹈」',
    `wearing` VARCHAR(128) NOT NULL DEFAULT '' COMMENT '正戴着的配饰，逗号分隔',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='鹈鹕伙伴';
