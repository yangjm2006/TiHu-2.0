package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.common.Result;
import com.tihu.backend.service.UserService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 湖畔成就徽章：和鹈鹕配饰错开，奖励读书的节奏、时辰和在湖边的交流。
 * <p>
 * 进度由读书记录实时算出；达成后写进 badge_award（V7），之后书或书评被删也不会收回。
 * 名字、说明和图标在前端 web/src/models/badge.ts，两边的门槛要一致。
 * 「读完」的时间取书架状态变成「读过」的时刻，按数据库服务器时间算。
 */
@RestController
@RequestMapping("/api/badges")
public class BadgeController {

    /** 徽章和门槛，顺序就是徽章墙上的顺序。 */
    enum Badge {
        ten_fish(10),       // 十鱼渔夫：同一个月里读完 10 本
        cross_current(5),   // 跨界洄游：连着读完 5 本，彼此没有相同的标签
        four_seasons(4),    // 四季垂钓：春夏秋冬都读完过书
        every_week(4),      // 周周有鱼：连续 4 周每周都读完至少一本
        dawn_mist(1),       // 晨雾早读：清晨 5–7 点读完一本
        midnight(3),        // 深夜垂钓：凌晨 0–4 点读完 3 本
        echo(10),           // 湖畔回声：书评收到 10 个赞
        scales(20),         // 秤鱼人：给 20 本书打分
        school(5),          // 鱼群相随：被 5 位读者关注
        full_creel(10),     // 满篓而归：一个书单里收进 10 本书
        first_bottle(1),    // 投瓶问湖：扔出第一个漂流瓶
        postman(5);         // 湖上邮差：给 5 个漂流瓶回信

        final int need;

        Badge(int need) {
            this.need = need;
        }
    }

    private static final String COUNTS_SQL = """
            SELECT
              (SELECT COUNT(*) FROM comment_like l
                 JOIN `comment` m ON m.id = l.comment_id AND m.is_deleted = 0
                 JOIN book b ON b.id = m.book_id AND b.is_deleted = 0
                 WHERE m.user_id = :id AND l.like_type = 0 AND l.user_id <> :id) AS likes,
              (SELECT COUNT(*) FROM rating r JOIN book b ON b.id = r.book_id AND b.is_deleted = 0
                 WHERE r.user_id = :id) AS ratings,
              (SELECT COUNT(*) FROM follow f JOIN `user` u ON u.id = f.follower_id AND u.is_deleted = 0
                 WHERE f.followee_id = :id AND f.follower_id <> :id) AS followers,
              (SELECT COALESCE(MAX(n), 0) FROM (
                 SELECT COUNT(*) AS n FROM book_list l
                   JOIN book_list_item i ON i.book_list_id = l.id
                   JOIN book b ON b.id = i.book_id AND b.is_deleted = 0
                   WHERE l.user_id = :id GROUP BY l.id) lists) AS biggest_list,
              (SELECT COUNT(*) FROM bottle WHERE sender_id = :id AND status NOT IN ('WITHDRAWN', 'REMOVED')) AS bottles,
              (SELECT COUNT(*) FROM bottle WHERE finder_id = :id AND status = 'REPLIED') AS replies
            """;

    private final JdbcClient jdbc;
    private final UserService users;

    public BadgeController(JdbcClient jdbc, UserService users) {
        this.jdbc = jdbc;
        this.users = users;
    }

    /** GET /api/badges/{userId}：某位读者的徽章墙。 */
    @GetMapping("/{userId:\\d+}")
    @Transactional
    public Result get(@PathVariable Long userId) {
        if (users.getById(userId) == null) {
            throw new ApiException(404, "用户不存在");
        }
        boolean own = StpUtil.isLogin() && StpUtil.getLoginIdAsLong() == userId;
        return Result.success(load(userId, own));
    }

    /** GET /api/badges/me：自己的徽章墙（带「新」标记）。 */
    @GetMapping("/me")
    @Transactional
    public Result mine() {
        return Result.success(load(StpUtil.getLoginIdAsLong(), true));
    }

    /** POST /api/badges/me/seen：在徽章墙上看过了，去掉「新」标记。 */
    @PostMapping("/me/seen")
    public Result seen() {
        jdbc.sql("UPDATE badge_award SET seen = 1 WHERE user_id = :id AND seen = 0")
                .param("id", StpUtil.getLoginIdAsLong()).update();
        return Result.success();
    }

    private Map<String, Object> load(long userId, boolean own) {
        Map<Badge, Long> progress = progress(userId);

        Map<String, Map<String, Object>> awarded = new HashMap<>();
        for (Map<String, Object> row : jdbc.sql("SELECT badge, earned_at, seen FROM badge_award WHERE user_id = :id")
                .param("id", userId).query().listOfRows()) {
            awarded.put((String) row.get("badge"), row);
        }
        for (Badge badge : Badge.values()) {
            if (progress.get(badge) >= badge.need && !awarded.containsKey(badge.name())) {
                jdbc.sql("INSERT IGNORE INTO badge_award (user_id, badge) VALUES (:id, :badge)")
                        .param("id", userId).param("badge", badge.name()).update();
                Map<String, Object> row = new HashMap<>();
                row.put("earned_at", LocalDateTime.now().withNano(0));
                row.put("seen", 0);
                awarded.put(badge.name(), row);
            }
        }

        List<Map<String, Object>> list = new ArrayList<>();
        for (Badge badge : Badge.values()) {
            Map<String, Object> award = awarded.get(badge.name());
            if (!own && award == null) continue;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", badge.name());
            item.put("progress", award == null ? Math.min(progress.get(badge), badge.need) : badge.need);
            item.put("need", badge.need);
            item.put("earned", award != null);
            item.put("earnedAt", award == null ? null : award.get("earned_at"));
            item.put("fresh", own && award != null && ((Number) award.get("seen")).intValue() == 0);
            list.add(item);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", String.valueOf(userId));
        data.put("badges", list);
        return data;
    }

    private Map<Badge, Long> progress(long userId) {
        List<Read> reads = jdbc.sql("""
                        SELECT c.book_id, COALESCE(c.update_time, c.create_time) AS read_at
                        FROM `collection` c JOIN book b ON b.id = c.book_id AND b.is_deleted = 0
                        WHERE c.user_id = :id AND c.status = 'READ'
                        ORDER BY read_at, c.id
                        """)
                .param("id", userId)
                .query((rs, rowNum) -> new Read(rs.getLong("book_id"), rs.getObject("read_at", LocalDateTime.class)))
                .list().stream().filter(read -> read.at() != null).toList();
        Map<Long, Set<Long>> tags = new HashMap<>();
        jdbc.sql("""
                        SELECT bt.book_id, bt.tag_id FROM `collection` c JOIN book_tag bt ON bt.book_id = c.book_id
                        WHERE c.user_id = :id AND c.status = 'READ'
                        """)
                .param("id", userId)
                .query((rs, rowNum) -> tags.computeIfAbsent(rs.getLong("book_id"), key -> new HashSet<>()).add(rs.getLong("tag_id")))
                .list();

        Map<String, Object> counts = jdbc.sql(COUNTS_SQL).param("id", userId).query().singleRow();

        Map<Badge, Long> progress = new LinkedHashMap<>();
        progress.put(Badge.ten_fish, bestMonth(reads));
        progress.put(Badge.cross_current, longestDisjointRun(reads, tags));
        progress.put(Badge.four_seasons, seasons(reads));
        progress.put(Badge.every_week, longestWeekStreak(reads));
        progress.put(Badge.dawn_mist, reads.stream().filter(read -> hourBetween(read, 5, 7)).count());
        progress.put(Badge.midnight, reads.stream().filter(read -> hourBetween(read, 0, 4)).count());
        progress.put(Badge.echo, number(counts.get("likes")));
        progress.put(Badge.scales, number(counts.get("ratings")));
        progress.put(Badge.school, number(counts.get("followers")));
        progress.put(Badge.full_creel, number(counts.get("biggest_list")));
        progress.put(Badge.first_bottle, number(counts.get("bottles")));
        progress.put(Badge.postman, number(counts.get("replies")));
        return progress;
    }

    /** 同一个自然月里最多读完几本。 */
    static long bestMonth(List<Read> reads) {
        Map<String, Long> months = new HashMap<>();
        for (Read read : reads) {
            months.merge(read.at().getYear() + "-" + read.at().getMonthValue(), 1L, Long::sum);
        }
        return months.values().stream().mapToLong(Long::longValue).max().orElse(0);
    }

    /** 按读完的顺序，最长的一段「彼此没有相同标签」的连续书。没有标签的书会让这段重新开始。 */
    static long longestDisjointRun(List<Read> reads, Map<Long, Set<Long>> tags) {
        Map<Long, Integer> lastSeen = new HashMap<>();
        int start = 0;
        long best = 0;
        for (int i = 0; i < reads.size(); i++) {
            Set<Long> current = tags.getOrDefault(reads.get(i).bookId(), Set.of());
            if (current.isEmpty()) {
                start = i + 1;
                continue;
            }
            for (long tag : current) {
                Integer previous = lastSeen.put(tag, i);
                if (previous != null) start = Math.max(start, previous + 1);
            }
            best = Math.max(best, i - start + 1L);
        }
        return best;
    }

    /** 在几个季节读完过书：春 3–5 月，夏 6–8 月，秋 9–11 月，冬 12–2 月。 */
    static long seasons(List<Read> reads) {
        return reads.stream().map(read -> read.at().getMonthValue() % 12 / 3).distinct().count();
    }

    /** 最长连续几周（周一到周日）每周都读完至少一本。 */
    static long longestWeekStreak(List<Read> reads) {
        TreeSet<LocalDate> weeks = new TreeSet<>();
        for (Read read : reads) {
            weeks.add(read.at().toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
        }
        long best = 0;
        long run = 0;
        LocalDate previous = null;
        for (LocalDate week : weeks) {
            run = previous != null && previous.plusWeeks(1).equals(week) ? run + 1 : 1;
            best = Math.max(best, run);
            previous = week;
        }
        return best;
    }

    /** from 点（含）到 to 点（不含）之间读完。 */
    private static boolean hourBetween(Read read, int from, int to) {
        int hour = read.at().getHour();
        return hour >= from && hour < to;
    }

    private static long number(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    record Read(long bookId, LocalDateTime at) {
    }
}
