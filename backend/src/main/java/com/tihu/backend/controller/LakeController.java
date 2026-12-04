package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.common.Result;
import com.tihu.backend.service.LakeFishKinds;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 鹈鹕湖：
 * 1. 鹈鹕捕鱼推荐 —— 按读者评分和书架里的标签口味，从湖里加权随机「捞」一本书。
 * 2. 我的书湖 —— 读者标记为「读过」的每本书是一条鱼，时间取状态变为读过的时刻。
 */
@RestController
@RequestMapping("/api/lake")
public class LakeController {

    /** 候选池上限：评分高的书优先进入候选，书库很大时也只在这些里抽。 */
    private static final int CANDIDATE_LIMIT = 400;
    /** 前端最多带回的「刚捞过」图书数，用来避免连续捞到同一本。 */
    private static final int EXCLUDE_LIMIT = 50;

    /**
     * 口味：评分按 (分数 - 5) 计入，书架上的书按状态计入。低于 5 分会拉低对应标签。
     */
    private static final String TASTE_SQL = """
            SELECT t.name AS tag, SUM(s.w) AS weight
            FROM (
                SELECT r.book_id, (r.score - 5) AS w FROM rating r WHERE r.user_id = :viewer
                UNION ALL
                SELECT c.book_id, CASE c.status WHEN 'READ' THEN 2 WHEN 'READING' THEN 2 ELSE 1 END
                FROM `collection` c WHERE c.user_id = :viewer
            ) s
            JOIN book b ON b.id = s.book_id AND b.is_deleted = 0
            JOIN book_tag bt ON bt.book_id = s.book_id
            JOIN tag t ON t.id = bt.tag_id
            GROUP BY t.name
            """;

    private final JdbcClient jdbc;
    private final LakeFishKinds fishKinds;

    public LakeController(JdbcClient jdbc, LakeFishKinds fishKinds) {
        this.jdbc = jdbc;
        this.fishKinds = fishKinds;
    }

    /**
     * 鹈鹕捕鱼：随机推荐一本书。访客也能捞，只是不按口味。
     * GET /api/lake/catch?exclude=1,2,3
     * 返回 {book, rarity: GOLD|SILVER|COMMON, matchedTags, personalized, onShelf}
     */
    @GetMapping("/catch")
    @Transactional(readOnly = true)
    public Result catchBook(@RequestParam(required = false) List<Long> exclude) {
        Long viewer = StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : null;
        Set<Long> excluded = new HashSet<>();
        if (exclude != null) {
            exclude.stream().filter(id -> id != null).limit(EXCLUDE_LIMIT).forEach(excluded::add);
        }

        Map<String, Double> taste = viewer == null ? Map.of() : loadTaste(viewer);
        boolean personalized = taste.values().stream().anyMatch(weight -> weight != 0);

        // 先在读者还没收藏、没打分的书里捞；全都捞过了再放宽到整片湖。
        List<Candidate> candidates = loadCandidates(viewer, excluded, true);
        if (candidates.isEmpty() && viewer != null) {
            candidates = loadCandidates(viewer, excluded, false);
        }
        if (candidates.isEmpty()) {
            throw new ApiException(404, "湖里暂时没有新的鱼了");
        }

        Map<Long, List<String>> tags = loadTags(candidates.stream().map(Candidate::id).toList());
        double[] weights = new double[candidates.size()];
        double total = 0;
        for (int i = 0; i < candidates.size(); i++) {
            Candidate candidate = candidates.get(i);
            double affinity = tags.getOrDefault(candidate.id(), List.of()).stream()
                    .mapToDouble(tag -> taste.getOrDefault(tag, 0d))
                    .sum();
            weights[i] = recommendationWeight(candidate.avgRating(), candidate.ratingCount(), affinity);
            total += weights[i];
        }

        double roll = ThreadLocalRandom.current().nextDouble(total);
        int picked = candidates.size() - 1;
        for (int i = 0; i < weights.length; i++) {
            roll -= weights[i];
            if (roll < 0) {
                picked = i;
                break;
            }
        }

        Candidate book = candidates.get(picked);
        List<String> bookTags = tags.getOrDefault(book.id(), List.of());
        List<String> matched = bookTags.stream()
                .filter(tag -> taste.getOrDefault(tag, 0d) > 0)
                .sorted(Comparator.comparingDouble((String tag) -> taste.get(tag)).reversed())
                .limit(3)
                .toList();

        Map<String, Object> bookInfo = new LinkedHashMap<>(jdbc.sql(
                        "SELECT title, author, cover, description FROM book WHERE id = :id AND is_deleted = 0")
                .param("id", book.id()).query().singleRow());
        bookInfo.put("id", String.valueOf(book.id()));
        bookInfo.put("averageScore", book.avgRating());
        bookInfo.put("ratingCount", book.ratingCount());
        bookInfo.put("tags", bookTags);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("book", bookInfo);
        data.put("rarity", rarity(book));
        data.put("matchedTags", matched);
        data.put("personalized", personalized);
        // 书架里的书都捞过一遍后会放宽到整片湖，此时告诉前端别再提供「收进想读」。
        data.put("onShelf", viewer != null && jdbc.sql(
                        "SELECT COUNT(*) FROM `collection` WHERE user_id = :viewer AND book_id = :book")
                .param("viewer", viewer).param("book", book.id())
                .query(Long.class).single() > 0);
        return Result.success(data);
    }

    /**
     * 我的书湖：所有「读过」的书，按读完时间排序，并返回当前评分。
     * GET /api/lake/fish
     */
    @GetMapping("/fish")
    public Result myFish() {
        long viewer = StpUtil.getLoginIdAsLong();
        String sql = """
                SELECT c.book_id, b.title, b.author, COALESCE(c.update_time, c.create_time) AS read_at, r.score,
                       (SELECT AVG(s.score) FROM rating s WHERE s.book_id = c.book_id) AS average_score,
                       f.kind
                FROM `collection` c
                JOIN book b ON b.id = c.book_id AND b.is_deleted = 0
                LEFT JOIN rating r ON r.user_id = c.user_id AND r.book_id = c.book_id
                LEFT JOIN lake_fish f ON f.user_id = c.user_id AND f.book_id = c.book_id
                WHERE c.user_id = :viewer AND c.status = 'READ'
                ORDER BY read_at, c.id
                """;
        List<Map<String, Object>> rows = jdbc.sql(sql).param("viewer", viewer).query().listOfRows();
        // 兜底：不经过书架接口进湖的鱼（比如直接改过数据库）在第一次被看到时定下鱼种。
        if (rows.stream().anyMatch(row -> row.get("kind") == null)) {
            rows.stream().filter(row -> row.get("kind") == null)
                    .forEach(row -> fishKinds.ensure(viewer, ((Number) row.get("book_id")).longValue()));
            rows = jdbc.sql(sql).param("viewer", viewer).query().listOfRows();
        }

        List<Long> ids = rows.stream().map(row -> ((Number) row.get("book_id")).longValue()).toList();
        Map<Long, List<String>> tags = loadTags(ids);
        List<Map<String, Object>> fish = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            long bookId = ((Number) row.get("book_id")).longValue();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("bookId", String.valueOf(bookId));
            item.put("title", row.get("title"));
            item.put("author", row.get("author"));
            item.put("readAt", toDateTime(row.get("read_at")));
            item.put("score", row.get("score") instanceof Number number ? number.intValue() : null);
            item.put("averageScore", row.get("average_score") instanceof Number number ? number.doubleValue() : null);
            item.put("tags", tags.getOrDefault(bookId, List.of()));
            item.put("kind", row.get("kind"));
            fish.add(item);
        }
        return Result.success(fish);
    }

    private Map<String, Double> loadTaste(long viewer) {
        Map<String, Double> taste = new HashMap<>();
        jdbc.sql(TASTE_SQL).param("viewer", viewer).query().listOfRows().forEach(row -> {
            Object weight = row.get("weight");
            if (row.get("tag") != null && weight instanceof Number number) {
                taste.put(row.get("tag").toString(), number.doubleValue());
            }
        });
        return taste;
    }

    private List<Candidate> loadCandidates(Long viewer, Set<Long> excluded, boolean onlyNew) {
        StringBuilder sql = new StringBuilder("""
                SELECT b.id, b.avg_rating, b.rating_count
                FROM book b
                WHERE b.is_deleted = 0
                """);
        Map<String, Object> params = new HashMap<>();
        if (!excluded.isEmpty()) {
            sql.append(" AND b.id NOT IN (:excluded)");
            params.put("excluded", excluded);
        }
        if (viewer != null && onlyNew) {
            sql.append("""
                     AND NOT EXISTS (SELECT 1 FROM `collection` c WHERE c.user_id = :viewer AND c.book_id = b.id)
                     AND NOT EXISTS (SELECT 1 FROM rating r WHERE r.user_id = :viewer AND r.book_id = b.id)
                    """);
            params.put("viewer", viewer);
        }
        sql.append(" ORDER BY b.avg_rating DESC, b.id DESC LIMIT ").append(CANDIDATE_LIMIT);

        return jdbc.sql(sql.toString()).params(params).query((rs, rowNum) -> {
            double avg = rs.getDouble("avg_rating");
            Double avgRating = rs.wasNull() ? null : avg;
            int count = rs.getInt("rating_count");
            int ratingCount = rs.wasNull() ? 0 : count;
            return new Candidate(rs.getLong("id"), avgRating, ratingCount);
        }).list();
    }

    private Map<Long, List<String>> loadTags(List<Long> bookIds) {
        if (bookIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return jdbc.sql("""
                        SELECT bt.book_id, t.name FROM book_tag bt JOIN tag t ON t.id = bt.tag_id
                        WHERE bt.book_id IN (:ids) ORDER BY bt.book_id, bt.id
                        """)
                .param("ids", bookIds)
                .query()
                .listOfRows()
                .stream()
                .collect(Collectors.groupingBy(
                        row -> ((Number) row.get("book_id")).longValue(),
                        LinkedHashMap::new,
                        Collectors.mapping(row -> row.get("name").toString(), Collectors.toList())));
    }

    /** 金鳞：9 分以上；银鳞：8 分以上；其余是青鳞。没人评分的书算青鳞。 */
    private static String rarity(Candidate book) {
        if (book.ratingCount() <= 0 || book.avgRating() == null) {
            return "COMMON";
        }
        if (book.avgRating() >= 9) {
            return "GOLD";
        }
        return book.avgRating() >= 8 ? "SILVER" : "COMMON";
    }

    private static String toDateTime(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().withNano(0).toString();
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime.withNano(0).toString();
        }
        return value == null ? null : value.toString();
    }

    static double recommendationWeight(Double averageScore, int ratingCount, double affinity) {
        double quality = averageScore == null || ratingCount == 0 ? 2.5 : averageScore / 2;
        return Math.max(1, 1 + quality + affinity * 3);
    }

    private record Candidate(long id, Double avgRating, int ratingCount) {
    }
}
