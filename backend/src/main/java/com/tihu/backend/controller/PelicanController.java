package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.common.Result;
import com.tihu.backend.service.UserService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToLongFunction;

/**
 * 鹈鹕伙伴：每位读者一只鹈鹕，跟着读过的书长大，用阅读里程碑解锁配饰。
 * 成长阶段和解锁条件都由读书记录实时算出；数据库只存名字和正戴着的配饰（V6 的 pelican 表）。
 * 阈值与前端 web/src/models/pelican.ts 保持一致。
 */
@RestController
@RequestMapping("/api/pelicans")
public class PelicanController {

    private static final int NAME_MAX_LENGTH = 8;

    /** 夜读：在 22 点到次日 5 点之间把书标记为「读过」（按数据库时间）。 */
    private static final String STATS_SQL = """
            SELECT
              (SELECT COUNT(*) FROM `collection` c JOIN book b ON b.id = c.book_id AND b.is_deleted = 0
                 WHERE c.user_id = :id AND c.status = 'READ') AS books_read,
              (SELECT COUNT(*) FROM `comment` m JOIN book b ON b.id = m.book_id AND b.is_deleted = 0
                 WHERE m.user_id = :id AND m.is_deleted = 0 AND m.parent_comment_id IS NULL) AS reviews,
              (SELECT COUNT(*) FROM book_list l WHERE l.user_id = :id AND l.is_public = 1) AS public_lists,
              (SELECT COUNT(DISTINCT bt.tag_id) FROM `collection` c
                 JOIN book b ON b.id = c.book_id AND b.is_deleted = 0
                 JOIN book_tag bt ON bt.book_id = c.book_id
                 WHERE c.user_id = :id AND c.status = 'READ') AS tag_kinds,
              (SELECT COUNT(*) FROM `collection` c JOIN book b ON b.id = c.book_id AND b.is_deleted = 0
                 WHERE c.user_id = :id AND c.status = 'READ'
                   AND (HOUR(COALESCE(c.update_time, c.create_time)) >= 22
                        OR HOUR(COALESCE(c.update_time, c.create_time)) < 5)) AS night_reads
            """;

    /** 配饰：同一部位一次只能戴一件。 */
    private enum Accessory {
        scarf("neck", Stats::booksRead, 3),
        glasses("face", Stats::booksRead, 10),
        hat("head", Stats::reviews, 5),
        lantern("hold", Stats::nightReads, 1),
        feather("tail", Stats::tagKinds, 5),
        satchel("body", Stats::publicLists, 1),
        crown("head", Stats::booksRead, 50);

        final String slot;
        final ToLongFunction<Stats> stat;
        final long need;

        Accessory(String slot, ToLongFunction<Stats> stat, long need) {
            this.slot = slot;
            this.stat = stat;
            this.need = need;
        }

        boolean unlockedBy(Stats stats) {
            return stat.applyAsLong(stats) >= need;
        }

        static Accessory find(String key) {
            return Arrays.stream(values()).filter(item -> item.name().equals(key)).findFirst().orElse(null);
        }
    }

    private final JdbcClient jdbc;
    private final UserService users;

    public PelicanController(JdbcClient jdbc, UserService users) {
        this.jdbc = jdbc;
        this.users = users;
    }

    /** GET /api/pelicans/{userId}：某位读者的鹈鹕。 */
    @GetMapping("/{userId:\\d+}")
    public Result get(@PathVariable Long userId) {
        if (users.getById(userId) == null) {
            throw new ApiException(404, "用户不存在");
        }
        return Result.success(load(userId));
    }

    /** GET /api/pelicans/me：自己的鹈鹕。 */
    @GetMapping("/me")
    public Result mine() {
        return Result.success(load(StpUtil.getLoginIdAsLong()));
    }

    /**
     * PUT /api/pelicans/me {name, wearing}：改名、换配饰。
     * 未解锁的配饰会被拒绝；同一部位给了多件时只保留最后一件。
     */
    @PutMapping("/me")
    public Result save(@RequestBody PelicanRequest request) {
        long userId = StpUtil.getLoginIdAsLong();
        String name = request == null || request.name() == null ? null : request.name().strip();
        if (name != null && name.isEmpty()) {
            name = null;
        }
        if (name != null) {
            if (name.codePointCount(0, name.length()) > NAME_MAX_LENGTH) {
                throw new ApiException(400, "名字最多 " + NAME_MAX_LENGTH + " 个字");
            }
            if (name.codePoints().anyMatch(Character::isISOControl)) {
                throw new ApiException(400, "名字里有无法显示的字符");
            }
        }

        Stats stats = stats(userId);
        List<Accessory> wearing = new ArrayList<>();
        List<String> keys = request == null || request.wearing() == null ? List.of() : request.wearing();
        if (keys.size() > Accessory.values().length) {
            throw new ApiException(400, "配饰太多了");
        }
        for (String key : keys) {
            Accessory accessory = Accessory.find(key);
            if (accessory == null) {
                throw new ApiException(400, "没有这件配饰");
            }
            if (!accessory.unlockedBy(stats)) {
                throw new ApiException(400, "这件配饰还没解锁");
            }
            wearing.removeIf(item -> item == accessory || item.slot.equals(accessory.slot));
            wearing.add(accessory);
        }

        jdbc.sql("""
                        INSERT INTO pelican (user_id, name, wearing) VALUES (:id, :name, :wearing)
                        ON DUPLICATE KEY UPDATE name = VALUES(name), wearing = VALUES(wearing)
                        """)
                .param("id", userId)
                .param("name", name)
                .param("wearing", String.join(",", wearing.stream().map(Enum::name).toList()))
                .update();
        return Result.success(load(userId));
    }

    private Map<String, Object> load(long userId) {
        Stats stats = stats(userId);
        Map<String, Object> saved = jdbc.sql("SELECT name, wearing FROM pelican WHERE user_id = :id")
                .param("id", userId).query().listOfRows().stream().findFirst().orElse(Map.of());

        // 读取时也再筛一遍：书被删、书评被删后，配饰可能不再满足条件
        List<String> wearing = new ArrayList<>();
        Object stored = saved.get("wearing");
        if (stored != null && !stored.toString().isBlank()) {
            for (String key : stored.toString().split(",")) {
                Accessory accessory = Accessory.find(key.strip());
                if (accessory != null && accessory.unlockedBy(stats) && !wearing.contains(accessory.name())) {
                    wearing.add(accessory.name());
                }
            }
        }

        Map<String, Object> statMap = new LinkedHashMap<>();
        statMap.put("booksRead", stats.booksRead());
        statMap.put("reviews", stats.reviews());
        statMap.put("publicLists", stats.publicLists());
        statMap.put("tagKinds", stats.tagKinds());
        statMap.put("nightReads", stats.nightReads());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", String.valueOf(userId));
        data.put("name", saved.get("name"));
        data.put("wearing", wearing);
        data.put("stats", statMap);
        return data;
    }

    private Stats stats(long userId) {
        return jdbc.sql(STATS_SQL).param("id", userId).query((rs, rowNum) -> new Stats(
                rs.getLong("books_read"),
                rs.getLong("reviews"),
                rs.getLong("public_lists"),
                rs.getLong("tag_kinds"),
                rs.getLong("night_reads"))).single();
    }

    private record Stats(long booksRead, long reviews, long publicLists, long tagKinds, long nightReads) {
    }

    public record PelicanRequest(String name, List<String> wearing) {
    }
}
