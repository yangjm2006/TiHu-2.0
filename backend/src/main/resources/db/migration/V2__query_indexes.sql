CREATE INDEX idx_book_catalog_page ON book (is_deleted, create_time, id);
CREATE INDEX idx_book_list_owner_page ON book_list (user_id, create_time, id);
CREATE INDEX idx_comment_book_page ON `comment` (book_id, is_deleted, create_time, id);
CREATE INDEX idx_comment_review_trend ON `comment` (is_deleted, parent_comment_id, create_time);
