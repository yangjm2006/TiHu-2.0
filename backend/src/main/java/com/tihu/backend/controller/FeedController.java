package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.tihu.backend.common.Result;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 关注动态：汇总我关注的读者最近发表的书评、公开书单和书架变化。
 */
@RestController
@RequestMapping("/api/feed")
public class FeedController {
    /**
     * 三类动态合并成一个时间线。被删除的书评、下架图书、私密书单和已注销读者不会出现。
     * 书架动态的时间取状态最近一次变化的时间。
     */
    private static final String FEED_SOURCE = """
            SELECT 'REVIEW' AS type, c.id AS item_id, c.user_id, c.create_time AS happened_at,
                   c.book_id, b.title AS book_title, b.cover AS book_cover, c.content,
                   NULL AS list_id, NULL AS list_title, NULL AS status
            FROM `comment` c
            JOIN `follow` f ON f.followee_id = c.user_id AND f.follower_id = :viewer
            JOIN book b ON b.id = c.book_id AND b.is_deleted = 0
            WHERE c.is_deleted = 0 AND c.parent_comment_id IS NULL
            UNION ALL
            SELECT 'BOOK_LIST', l.id, l.user_id, l.create_time,
                   NULL, NULL, NULL, l.description,
                   l.id, l.title, NULL
            FROM book_list l
            JOIN `follow` f ON f.followee_id = l.user_id AND f.follower_id = :viewer
            WHERE l.is_public = 1 OR l.is_public IS NULL
            UNION ALL
            SELECT 'SHELF', s.id, s.user_id, COALESCE(s.update_time, s.create_time),
                   s.book_id, b.title, b.cover, NULL,
                   NULL, NULL, s.status
            FROM `collection` s
            JOIN `follow` f ON f.followee_id = s.user_id AND f.follower_id = :viewer
            JOIN book b ON b.id = s.book_id AND b.is_deleted = 0
            """;

    private final JdbcClient jdbc;

    public FeedController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * GET /api/feed?page=1&size=10
     */
    @GetMapping
    public Result feed(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "10") int size) {
        long viewer = StpUtil.getLoginIdAsLong();
        int safePage = Math.max(1, Math.min(page, 1000));
        int safeSize = Math.max(1, Math.min(size, 30));

        long total = jdbc.sql("SELECT COUNT(*) FROM (" + FEED_SOURCE + ") feed "
                        + "JOIN `user` u ON u.id = feed.user_id AND u.is_deleted = 0")
                .param("viewer", viewer)
                .query(Long.class).single();

        List<FeedItem> records = jdbc.sql("SELECT feed.*, u.username, u.avatar FROM (" + FEED_SOURCE + ") feed "
                        + "JOIN `user` u ON u.id = feed.user_id AND u.is_deleted = 0 "
                        + "ORDER BY feed.happened_at DESC, feed.type, feed.item_id DESC "
                        + "LIMIT :limit OFFSET :offset")
                .param("viewer", viewer)
                .param("limit", safeSize)
                .param("offset", (safePage - 1) * safeSize)
                .query((row, index) -> new FeedItem(
                        row.getString("type") + "-" + row.getString("item_id"),
                        row.getString("type"),
                        row.getObject("happened_at", LocalDateTime.class),
                        new ReaderController.Reader(row.getString("user_id"), row.getString("username"), row.getString("avatar")),
                        row.getString("book_id"),
                        row.getString("book_title"),
                        row.getString("book_cover"),
                        row.getString("content"),
                        row.getString("list_id"),
                        row.getString("list_title"),
                        row.getString("status")))
                .list();

        return Result.success(Map.of(
                "records", records,
                "total", total,
                "pages", (total + safeSize - 1) / safeSize,
                "current", safePage,
                "size", safeSize));
    }

    public record FeedItem(String id, String type, LocalDateTime time, ReaderController.Reader reader,
                           String bookId, String bookTitle, String bookCover, String content,
                           String listId, String listTitle, String status) {}
}
