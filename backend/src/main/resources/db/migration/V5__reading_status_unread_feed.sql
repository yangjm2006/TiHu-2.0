-- 阅读状态：收藏升级为书架，记录想读、在读、读过。已有收藏默认归为「想读」。
ALTER TABLE `collection`
    ADD COLUMN `status` VARCHAR(16) NOT NULL DEFAULT 'WANT' COMMENT '阅读状态：WANT/READING/READ',
    ADD COLUMN `update_time` DATETIME NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '状态更新时间';
UPDATE `collection` SET `update_time` = `create_time`;
CREATE INDEX idx_collection_user_status ON `collection` (user_id, status, create_time, id);

-- 私信已读：read_at 为空表示接收者尚未阅读。升级前的历史消息视为已读，避免一次涌出大量未读。
ALTER TABLE `message`
    ADD COLUMN `read_at` DATETIME NULL COMMENT '接收者读取时间';
UPDATE `message` SET `read_at` = `create_time`;
CREATE INDEX idx_message_unread ON `message` (receiver_id, read_at, sender_id);
