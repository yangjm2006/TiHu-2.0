package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.common.Constants;
import com.tihu.backend.common.Result;
import com.tihu.backend.entity.User;
import com.tihu.backend.service.FollowService;
import com.tihu.backend.service.UserService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/readers")
public class ReaderController {
    private final UserService users;
    private final FollowService follows;
    private final JdbcClient jdbc;

    public ReaderController(UserService users, FollowService follows, JdbcClient jdbc) {
        this.users = users;
        this.follows = follows;
        this.jdbc = jdbc;
    }

    @GetMapping("/search")
    public Result search(@RequestParam String username) {
        String name = username.trim();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > Constants.USERNAME_MAX_LENGTH) {
            throw new ApiException(400, "请输入有效的用户名");
        }
        return Result.success(summary(users.getUserByUsername(name)));
    }

    @GetMapping("/{id}")
    public Result profile(@PathVariable Long id) {
        User user = users.getById(id);
        Reader reader = summary(user);
        long viewer = StpUtil.getLoginIdAsLong();
        var reviews = jdbc.sql("""
                SELECT c.id, c.book_id, b.title, c.content
                FROM `comment` c
                JOIN book b ON b.id = c.book_id AND b.is_deleted = 0
                WHERE c.user_id = :id AND c.is_deleted = 0 AND c.parent_comment_id IS NULL
                ORDER BY c.create_time DESC, c.id DESC
                LIMIT 5
                """).param("id", id).query((row, index) -> new RecentReview(row.getString("id"),
                        row.getString("book_id"), row.getString("title"), row.getString("content"))).list();
        var bookLists = jdbc.sql("""
                SELECT id, title
                FROM book_list
                WHERE user_id = :id AND (is_public = 1 OR is_public IS NULL)
                ORDER BY update_time DESC, id DESC
                LIMIT 5
                """).param("id", id).query((row, index) -> new PublicList(row.getString("id"),
                        row.getString("title"))).list();

        return Result.success(new Profile(reader, user.getBio(), follows.getFolloweeCount(id),
                follows.getFollowerCount(id), viewer != id && follows.isFollowing(viewer, id), reviews, bookLists));
    }

    private Reader summary(User user) {
        if (user == null) throw new ApiException(404, "用户不存在");
        return new Reader(user.getId().toString(), user.getUsername(), user.getAvatar());
    }

    public record Reader(String id, String username, String avatar) {}
    public record RecentReview(String id, String bookId, String bookTitle, String content) {}
    public record PublicList(String id, String title) {}
    public record Profile(Reader reader, String bio, long followingCount, long followerCount,
                          boolean following, List<RecentReview> reviews, List<PublicList> bookLists) {}
}
