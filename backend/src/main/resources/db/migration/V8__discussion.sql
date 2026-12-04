CREATE TABLE discussion_post (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    title VARCHAR(100) NOT NULL,
    content TEXT NOT NULL,
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    edit_time DATETIME(6) NULL,
    PRIMARY KEY (id),
    KEY idx_discussion_post_feed (is_deleted, create_time, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE discussion_comment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    post_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    root_id BIGINT NULL,
    parent_id BIGINT NULL,
    content TEXT NOT NULL,
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    edit_time DATETIME(6) NULL,
    PRIMARY KEY (id),
    KEY idx_discussion_comment_thread (post_id, root_id, id),
    KEY idx_discussion_comment_count (post_id, is_deleted),
    KEY idx_discussion_reply_count (root_id, is_deleted, id),
    CONSTRAINT fk_discussion_comment_post FOREIGN KEY (post_id) REFERENCES discussion_post (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE discussion_post_like (
    post_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    PRIMARY KEY (post_id, user_id),
    CONSTRAINT fk_discussion_post_like FOREIGN KEY (post_id) REFERENCES discussion_post (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE discussion_comment_like (
    comment_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    PRIMARY KEY (comment_id, user_id),
    CONSTRAINT fk_discussion_comment_like FOREIGN KEY (comment_id) REFERENCES discussion_comment (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
