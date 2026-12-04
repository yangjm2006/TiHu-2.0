package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.common.PageData;
import com.tihu.backend.common.Result;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/discussion/posts")
public class DiscussionController {
    private static final String POST_FIELDS = """
            p.id, u.id AS author_id, u.username, p.title, p.create_time, p.edit_time,
            (SELECT COUNT(*) FROM discussion_post_like l WHERE l.post_id = p.id) AS likes,
            EXISTS(SELECT 1 FROM discussion_post_like l WHERE l.post_id = p.id AND l.user_id = :viewer) AS liked,
            (SELECT COUNT(*) FROM discussion_comment c WHERE c.post_id = p.id AND c.is_deleted = 0) AS comments
            """;
    private static final String POST_SOURCE = """
            FROM discussion_post p
            LEFT JOIN `user` u ON u.id = p.user_id AND u.is_deleted = 0
            WHERE p.is_deleted = 0
            """;
    private static final String REPLY_COUNT = """
            (SELECT COUNT(*) FROM discussion_comment r WHERE r.root_id = c.id AND r.is_deleted = 0)
            """;
    private static final String COMMENT_FIELDS = """
            c.id, c.parent_id, c.is_deleted, c.create_time, c.edit_time,
            CASE WHEN c.is_deleted = 0 THEN c.content END AS content,
            u.id AS author_id, u.username, pu.username AS reply_to,
            (SELECT COUNT(*) FROM discussion_comment_like l WHERE l.comment_id = c.id) AS likes,
            EXISTS(SELECT 1 FROM discussion_comment_like l WHERE l.comment_id = c.id AND l.user_id = :viewer) AS liked
            """;
    private static final String COMMENT_SOURCE = """
            FROM discussion_comment c
            LEFT JOIN `user` u ON u.id = c.user_id AND u.is_deleted = 0 AND c.is_deleted = 0
            LEFT JOIN discussion_comment parent ON parent.id = c.parent_id AND parent.is_deleted = 0
            LEFT JOIN `user` pu ON pu.id = parent.user_id AND pu.is_deleted = 0
            """;
    private final JdbcClient jdbc;

    public DiscussionController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Result posts(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "12") int size) {
        PageRequest paging = new PageRequest(page, size);
        long total = jdbc.sql("SELECT COUNT(*) FROM discussion_post WHERE is_deleted = 0").query(Long.class).single();
        List<Post> posts = jdbc.sql("SELECT " + POST_FIELDS + ", LEFT(p.content, 180) AS content " + POST_SOURCE
                        + "ORDER BY p.create_time DESC, p.id DESC LIMIT :size OFFSET :offset")
                .param("viewer", viewer()).param("size", paging.size()).param("offset", paging.offset())
                .query(DiscussionController::mapPost).list();
        return paging.result(posts, total);
    }

    @GetMapping("/{postId}")
    public Result post(@PathVariable long postId) {
        Post post = jdbc.sql("SELECT " + POST_FIELDS + ", p.content " + POST_SOURCE + "AND p.id = :id")
                .param("viewer", viewer()).param("id", postId)
                .query(DiscussionController::mapPost).optional().orElseThrow(DiscussionController::missingPost);
        return Result.success(post);
    }

    @PostMapping
    @Transactional
    public Result publish(@RequestBody PostInput input) {
        jdbc.sql("INSERT INTO discussion_post (user_id, title, content) VALUES (:me, :title, :content)")
                .param("me", StpUtil.getLoginIdAsLong())
                .param("title", clean(input.title(), 100, "标题"))
                .param("content", clean(input.content(), 6000, "正文")).update();
        return Result.success(new Created(lastInsertId()));
    }

    @PutMapping("/{postId}")
    @Transactional
    public Result editPost(@PathVariable long postId, @RequestBody PostInput input) {
        requireOwner(lockPost(postId), false);
        jdbc.sql("UPDATE discussion_post SET title = :title, content = :content, edit_time = CURRENT_TIMESTAMP(6) WHERE id = :id")
                .param("id", postId).param("title", clean(input.title(), 100, "标题"))
                .param("content", clean(input.content(), 6000, "正文")).update();
        return post(postId);
    }

    @DeleteMapping("/{postId}")
    @Transactional
    public Result removePost(@PathVariable long postId) {
        requireOwner(lockPost(postId), true);
        jdbc.sql("UPDATE discussion_post SET is_deleted = 1 WHERE id = :id").param("id", postId).update();
        return Result.success();
    }

    @PutMapping("/{postId}/like")
    @Transactional
    public Result likePost(@PathVariable long postId, @RequestBody LikeInput input) {
        lockPost(postId);
        return Result.success(setLike("discussion_post_like", "post_id", postId, input));
    }

    @GetMapping("/{postId}/comments")
    @Transactional(readOnly = true)
    public Result comments(@PathVariable long postId,
                           @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "12") int size) {
        requirePost(postId);
        PageRequest paging = new PageRequest(page, size);
        String roots = """
                WHERE c.post_id = :post AND c.root_id IS NULL AND
                      (c.is_deleted = 0 OR EXISTS(SELECT 1 FROM discussion_comment r
                                                    WHERE r.root_id = c.id AND r.is_deleted = 0))
                """;
        long total = jdbc.sql("SELECT COUNT(*) FROM discussion_comment c " + roots)
                .param("post", postId).query(Long.class).single();
        List<Comment> records = jdbc.sql("SELECT " + COMMENT_FIELDS + ", " + REPLY_COUNT + " AS replies "
                        + COMMENT_SOURCE + roots + "ORDER BY c.id DESC LIMIT :size OFFSET :offset")
                .param("viewer", viewer()).param("post", postId)
                .param("size", paging.size()).param("offset", paging.offset())
                .query(DiscussionController::mapComment).list();
        return paging.result(records, total);
    }

    @GetMapping("/{postId}/comments/{commentId}/replies")
    @Transactional(readOnly = true)
    public Result replies(@PathVariable long postId, @PathVariable long commentId,
                          @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "12") int size) {
        requirePost(postId);
        if (loadComment(postId, commentId, true).rootId() != null) {
            throw new ApiException(404, "评论不存在");
        }
        PageRequest paging = new PageRequest(page, size);
        String replies = "WHERE c.root_id = :root AND c.post_id = :post AND c.is_deleted = 0 ";
        long total = jdbc.sql("SELECT COUNT(*) FROM discussion_comment c " + replies)
                .param("root", commentId).param("post", postId).query(Long.class).single();
        List<Comment> records = jdbc.sql("SELECT " + COMMENT_FIELDS + ", 0 AS replies "
                        + COMMENT_SOURCE + replies + "ORDER BY c.id DESC LIMIT :size OFFSET :offset")
                .param("viewer", viewer()).param("root", commentId).param("post", postId)
                .param("size", paging.size()).param("offset", paging.offset())
                .query(DiscussionController::mapComment).list();
        return paging.result(records, total);
    }

    @PostMapping("/{postId}/comments")
    @Transactional
    public Result comment(@PathVariable long postId, @RequestBody CommentInput input) {
        long me = StpUtil.getLoginIdAsLong();
        lockPost(postId);
        Long parent = input.parentId();
        Long root = null;
        if (parent != null) {
            Long existingRoot = loadComment(postId, parent, false).rootId();
            root = existingRoot == null ? parent : existingRoot;
        }
        jdbc.sql("""
                        INSERT INTO discussion_comment (post_id, user_id, root_id, parent_id, content)
                        VALUES (:post, :me, :root, :parent, :content)
                        """)
                .param("post", postId).param("me", me).param("root", root).param("parent", parent)
                .param("content", clean(input.content(), 1000, "评论")).update();
        return Result.success();
    }

    @PutMapping("/{postId}/comments/{commentId}")
    @Transactional
    public Result editComment(@PathVariable long postId, @PathVariable long commentId, @RequestBody CommentInput input) {
        lockPost(postId);
        requireOwner(loadComment(postId, commentId, false).authorId(), false);
        jdbc.sql("UPDATE discussion_comment SET content = :content, edit_time = CURRENT_TIMESTAMP(6) WHERE id = :id")
                .param("id", commentId).param("content", clean(input.content(), 1000, "评论")).update();
        return Result.success();
    }

    @DeleteMapping("/{postId}/comments/{commentId}")
    @Transactional
    public Result removeComment(@PathVariable long postId, @PathVariable long commentId) {
        lockPost(postId);
        requireOwner(loadComment(postId, commentId, false).authorId(), true);
        jdbc.sql("UPDATE discussion_comment SET is_deleted = 1 WHERE id = :id").param("id", commentId).update();
        return Result.success();
    }

    @PutMapping("/{postId}/comments/{commentId}/like")
    @Transactional
    public Result likeComment(@PathVariable long postId, @PathVariable long commentId, @RequestBody LikeInput input) {
        lockPost(postId);
        loadComment(postId, commentId, false);
        return Result.success(setLike("discussion_comment_like", "comment_id", commentId, input));
    }

    private LikeState setLike(String table, String targetColumn, long id, LikeInput input) {
        if (input.liked() == null) throw new ApiException("缺少点赞状态");
        long me = StpUtil.getLoginIdAsLong();
        boolean liked = input.liked();
        String filter = targetColumn + " = :id";
        String update = liked
                ? "INSERT INTO " + table + " (" + targetColumn + ", user_id) VALUES (:id, :me) ON DUPLICATE KEY UPDATE user_id = :me"
                : "DELETE FROM " + table + " WHERE " + filter + " AND user_id = :me";
        jdbc.sql(update).param("id", id).param("me", me).update();
        long count = jdbc.sql("SELECT COUNT(*) FROM " + table + " WHERE " + filter)
                .param("id", id).query(Long.class).single();
        return new LikeState(count, liked);
    }

    private void requirePost(long id) {
        jdbc.sql("SELECT id FROM discussion_post WHERE id = :id AND is_deleted = 0")
                .param("id", id).query(Long.class).optional().orElseThrow(DiscussionController::missingPost);
    }

    // Every mutation of a thread locks its post first so a delete cannot race an interaction.
    private long lockPost(long id) {
        return jdbc.sql("SELECT user_id FROM discussion_post WHERE id = :id AND is_deleted = 0 FOR UPDATE")
                .param("id", id).query(Long.class).optional().orElseThrow(DiscussionController::missingPost);
    }

    private CommentTarget loadComment(long postId, long id, boolean includeDeleted) {
        return jdbc.sql("""
                        SELECT user_id, root_id FROM discussion_comment WHERE post_id = :post AND id = :id
                        """ + (includeDeleted ? "" : " AND is_deleted = 0"))
                .param("post", postId).param("id", id)
                .query((row, index) -> new CommentTarget(row.getLong("user_id"), row.getObject("root_id", Long.class)))
                .optional().orElseThrow(() -> new ApiException(404, "评论不存在或已删除"));
    }

    private static ApiException missingPost() {
        return new ApiException(404, "帖子不存在或已删除");
    }

    private static void requireOwner(long owner, boolean adminMayRemove) {
        if (StpUtil.getLoginIdAsLong() != owner && !(adminMayRemove && StpUtil.hasRole("ADMIN"))) {
            throw new ApiException(403, "无权操作这条内容");
        }
    }

    private static long viewer() {
        return StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : 0L;
    }

    private String lastInsertId() {
        return jdbc.sql("SELECT LAST_INSERT_ID()").query(String.class).single();
    }

    private static String clean(String input, int limit, String field) {
        String value = input == null ? "" : input.strip();
        if (value.isBlank()) throw new ApiException(field + "不能为空");
        if (value.length() > limit) throw new ApiException(field + "不能超过 " + limit + " 字符");
        return value;
    }

    private static Post mapPost(ResultSet row, int index) throws SQLException {
        return new Post(row.getString("id"), author(row), row.getString("title"), row.getString("content"),
                row.getObject("create_time", LocalDateTime.class), row.getObject("edit_time", LocalDateTime.class),
                row.getLong("likes"), row.getBoolean("liked"), row.getLong("comments"));
    }

    private static Comment mapComment(ResultSet row, int index) throws SQLException {
        boolean deleted = row.getBoolean("is_deleted");
        return new Comment(row.getString("id"), author(row), row.getString("content"),
                row.getString("parent_id"), row.getString("reply_to"), deleted,
                row.getObject("create_time", LocalDateTime.class),
                deleted ? null : row.getObject("edit_time", LocalDateTime.class),
                deleted ? 0 : row.getLong("likes"), !deleted && row.getBoolean("liked"), row.getLong("replies"));
    }

    private static Author author(ResultSet row) throws SQLException {
        String id = row.getString("author_id");
        return id == null ? null : new Author(id, row.getString("username"));
    }

    private record PageRequest(int page, int size) {
        PageRequest {
            page = Math.max(1, page);
            size = Math.clamp(size, 1, 30);
        }
        long offset() { return (page - 1L) * size; }
        <T> Result result(List<T> records, long total) {
            return Result.success(new PageData<>(records, total, (total + size - 1) / size, page, size));
        }
    }

    private record CommentTarget(long authorId, Long rootId) {}
    public record Author(String id, String username) {}
    public record PostInput(String title, String content) {}
    public record CommentInput(String content, Long parentId) {}
    public record LikeInput(Boolean liked) {}
    public record LikeState(long likes, boolean liked) {}
    public record Created(String id) {}
    public record Post(String id, Author author, String title, String content, LocalDateTime createTime,
                       LocalDateTime editTime, long likes, boolean liked, long comments) {}
    public record Comment(String id, Author author, String content, String parentId, String replyTo, boolean deleted,
                          LocalDateTime createTime, LocalDateTime editTime, long likes, boolean liked, long replies) {}
}
