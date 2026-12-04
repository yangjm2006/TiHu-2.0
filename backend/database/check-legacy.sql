-- Run against an isolated copy of the TiHu 1.0 schema before marking it as V1.
SELECT table_name
FROM information_schema.tables
WHERE table_schema = DATABASE()
  AND table_name IN ('user', 'role', 'user_role', 'book', 'tag', 'book_tag',
    'rating', 'comment', 'comment_like', 'collection', 'book_list',
    'book_list_item', 'follow', 'message')
ORDER BY table_name;

SELECT table_name, column_name, column_type, is_nullable
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND (table_name, column_name) IN (('user', 'avatar'), ('book', 'cover'), ('book', 'avg_rating'))
ORDER BY table_name, column_name;

-- A missing parent here means the row was physically removed.
-- Soft-deleted parent rows still count as present.
SELECT 'book_tag' AS association, COUNT(*) AS orphan_count
FROM book_tag r LEFT JOIN book b ON b.id = r.book_id LEFT JOIN tag t ON t.id = r.tag_id
WHERE b.id IS NULL OR t.id IS NULL
UNION ALL
SELECT 'book_list_item', COUNT(*)
FROM book_list_item r LEFT JOIN book_list l ON l.id = r.book_list_id LEFT JOIN book b ON b.id = r.book_id
WHERE l.id IS NULL OR b.id IS NULL
UNION ALL
SELECT 'book_list', COUNT(*)
FROM book_list l LEFT JOIN `user` u ON u.id = l.user_id WHERE u.id IS NULL
UNION ALL
SELECT 'rating', COUNT(*)
FROM rating r LEFT JOIN `user` u ON u.id = r.user_id LEFT JOIN book b ON b.id = r.book_id
WHERE u.id IS NULL OR b.id IS NULL
UNION ALL
SELECT 'collection', COUNT(*)
FROM collection c LEFT JOIN `user` u ON u.id = c.user_id LEFT JOIN book b ON b.id = c.book_id
WHERE u.id IS NULL OR b.id IS NULL
UNION ALL
SELECT 'comment', COUNT(*)
FROM `comment` c
LEFT JOIN `user` u ON u.id = c.user_id
LEFT JOIN book b ON b.id = c.book_id
LEFT JOIN `comment` p ON p.id = c.parent_comment_id
WHERE u.id IS NULL OR b.id IS NULL OR (c.parent_comment_id IS NOT NULL AND p.id IS NULL)
UNION ALL
SELECT 'comment_like', COUNT(*)
FROM comment_like v LEFT JOIN `user` u ON u.id = v.user_id LEFT JOIN `comment` c ON c.id = v.comment_id
WHERE u.id IS NULL OR c.id IS NULL
UNION ALL
SELECT 'user_role', COUNT(*)
FROM user_role r LEFT JOIN `user` u ON u.id = r.user_id LEFT JOIN role k ON k.role_name = r.role_name
WHERE u.id IS NULL OR k.id IS NULL
UNION ALL
SELECT 'follow', COUNT(*)
FROM follow f LEFT JOIN `user` a ON a.id = f.follower_id LEFT JOIN `user` b ON b.id = f.followee_id
WHERE a.id IS NULL OR b.id IS NULL
UNION ALL
SELECT 'message', COUNT(*)
FROM message m LEFT JOIN `user` a ON a.id = m.sender_id LEFT JOIN `user` b ON b.id = m.receiver_id
WHERE a.id IS NULL OR b.id IS NULL;

SELECT 'book_tag' AS association, COUNT(*) AS duplicate_groups
FROM (SELECT book_id, tag_id FROM book_tag GROUP BY book_id, tag_id HAVING COUNT(*) > 1) duplicates
UNION ALL
SELECT 'book_list_item', COUNT(*)
FROM (SELECT book_list_id, book_id FROM book_list_item GROUP BY book_list_id, book_id HAVING COUNT(*) > 1) duplicates
UNION ALL
SELECT 'rating', COUNT(*)
FROM (SELECT user_id, book_id FROM rating GROUP BY user_id, book_id HAVING COUNT(*) > 1) duplicates
UNION ALL
SELECT 'collection', COUNT(*)
FROM (SELECT user_id, book_id FROM collection GROUP BY user_id, book_id HAVING COUNT(*) > 1) duplicates
UNION ALL
SELECT 'comment_like', COUNT(*)
FROM (SELECT user_id, comment_id FROM comment_like GROUP BY user_id, comment_id HAVING COUNT(*) > 1) duplicates;
