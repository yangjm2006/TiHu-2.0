package com.tihu.backend.service;

import com.tihu.backend.common.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class DashboardService {
    private static final int DEFAULT_DAYS = 14;
    private static final int MAX_DAYS = 90;
    private static final LocalDate MIN_DATE = LocalDate.of(1000, 1, 1);
    private final JdbcClient jdbc;

    public DashboardService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Overview overview(LocalDate startDate, LocalDate endDate) {
        // Existing DATETIME values follow the database calendar.
        LocalDate today = jdbc.sql("SELECT CURRENT_DATE").query(LocalDate.class).single();
        Period period = resolvePeriod(startDate, endDate, today);
        LocalDate first = period.startDate();
        LocalDate last = period.endDate();

        var counts = jdbc.sql("""
                SELECT (SELECT COUNT(*) FROM book WHERE is_deleted = 0) AS book_count,
                       (SELECT COUNT(*) FROM tag) AS tag_count,
                       (SELECT COUNT(*) FROM `user` WHERE is_deleted = 0) AS user_count,
                       (SELECT COUNT(*) FROM `comment` WHERE is_deleted = 0) AS review_count
                """).query((row, index) -> new Counts(row.getLong("book_count"), row.getLong("tag_count"),
                        row.getLong("user_count"), row.getLong("review_count"))).single();

        var rankings = jdbc.sql("""
                SELECT id, title, avg_rating
                FROM book
                WHERE is_deleted = 0 AND rating_count > 0 AND avg_rating IS NOT NULL
                ORDER BY avg_rating DESC, title ASC, id ASC
                LIMIT 8
                """).query((row, index) -> new RankedBook(
                        row.getString("id"), row.getString("title"), row.getBigDecimal("avg_rating"))).list();

        var tagDistribution = jdbc.sql("""
                SELECT t.name, COUNT(*) AS book_count
                FROM tag t
                JOIN book_tag bt ON bt.tag_id = t.id
                JOIN book b ON b.id = bt.book_id AND b.is_deleted = 0
                GROUP BY t.id, t.name
                ORDER BY book_count DESC, t.name ASC, t.id ASC
                LIMIT 10
                """).query((row, index) -> new TagCount(row.getString("name"),
                        row.getLong("book_count"))).list();

        var totals = jdbc.sql("""
                SELECT DATE(create_time) AS review_day, COUNT(*) AS daily_count
                FROM `comment`
                WHERE is_deleted = 0 AND parent_comment_id IS NULL
                  AND create_time >= :start AND create_time < :end
                GROUP BY DATE(create_time)
                """)
                .param("start", first.atStartOfDay())
                .param("end", last.plusDays(1).atStartOfDay())
                .query((row, index) -> new ReviewDay(row.getObject("review_day", LocalDate.class),
                        row.getLong("daily_count")))
                .list().stream().collect(Collectors.toMap(ReviewDay::date, ReviewDay::count));
        var trend = first.datesUntil(last.plusDays(1))
                .map(day -> new ReviewDay(day, totals.getOrDefault(day, 0L))).toList();

        var activity = jdbc.sql("""
                SELECT COALESCE(SUM(request_count), 0) AS requests,
                       COALESCE(SUM(error_count), 0) AS errors,
                       COALESCE(SUM(successful_login_count), 0) AS logins
                FROM api_daily_metrics
                WHERE metric_date BETWEEN :first AND :last
                """)
                .param("first", first).param("last", last)
                .query((row, index) -> new ApiActivity(
                        row.getLong("requests"), row.getLong("errors"), row.getLong("logins")))
                .single();

        return new Overview(counts.books(), counts.tags(), counts.users(), counts.reviews(),
                rankings, trend, activity, tagDistribution, period);
    }

    private Period resolvePeriod(LocalDate startDate, LocalDate endDate, LocalDate today) {
        if (startDate == null && endDate == null) {
            return new Period(today.minusDays(DEFAULT_DAYS - 1L), today, today);
        }
        if (startDate == null || endDate == null) {
            throw new ApiException(400, "请同时填写开始日期和结束日期");
        }
        if (startDate.isBefore(MIN_DATE) || startDate.isAfter(endDate) || endDate.isAfter(today)) {
            throw new ApiException(400, "日期范围无效，结束日期最晚为今天");
        }
        if (ChronoUnit.DAYS.between(startDate, endDate) >= MAX_DAYS) {
            throw new ApiException(400, "统计范围最多为 90 天");
        }
        return new Period(startDate, endDate, today);
    }

    private record Counts(long books, long tags, long users, long reviews) {}

    public record Overview(long books, long tags, long users, long reviews,
                           List<RankedBook> rankings, List<ReviewDay> reviewTrend, ApiActivity apiActivity,
                           List<TagCount> tagDistribution, Period period) {}

    public record Period(LocalDate startDate, LocalDate endDate, LocalDate today) {}

    public record TagCount(String name, long bookCount) {}

    public record ApiActivity(long requests, long errors, long logins) {}

    public record RankedBook(String id, String title, BigDecimal averageScore) {}

    public record ReviewDay(LocalDate date, long count) {}
}
