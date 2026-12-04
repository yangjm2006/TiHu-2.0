package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.common.Result;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 漂流瓶书评：读者把一句书摘装进瓶子扔进湖里，瓶子随机漂到另一位读者手里，对方可以回一句话。
 * <p>
 * 规则（前端 web/src/models/bottle.ts 里有同样的数字）：
 * 每天最多扔 3 个、捞 5 个；手里一次只能拿一个没回的瓶子，3 天不回会自己漂走；
 * 书摘 120 字、附言和回信各 50 字，不能带链接；被举报 2 次的瓶子先收起来等管理员处理。
 */
@RestController
@RequestMapping("/api/bottles")
public class BottleController {

    static final int QUOTE_MAX = 120;
    static final int NOTE_MAX = 50;
    static final int REPLY_MAX = 50;
    static final int REASON_MAX = 100;
    static final int THROW_PER_DAY = 3;
    static final int PICK_PER_DAY = 5;
    static final int HOLD_DAYS = 3;
    static final int HIDE_AFTER_REPORTS = 2;
    private static final int LIST_LIMIT = 30;

    private static final Pattern LINK = Pattern.compile("(?i)(https?://|www\\.)");

    /** 瓶子连同书和两位读者的名字。 */
    private static final String SELECT_BOTTLE = """
            SELECT bt.*, b.title AS book_title, b.author AS book_author, b.is_deleted AS book_deleted,
                   s.username AS sender_name, f.username AS finder_name
            FROM bottle bt
            JOIN book b ON b.id = bt.book_id
            LEFT JOIN `user` s ON s.id = bt.sender_id
            LEFT JOIN `user` f ON f.id = bt.finder_id
            """;

    private final JdbcClient jdbc;

    public BottleController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * GET /api/bottles：我的漂流瓶总览——手里的瓶子、扔出去的、回过的，以及今天还能扔几个、捞几个。
     * 读过之后，扔出去的瓶子收到的新回信标记为已看。
     */
    @GetMapping
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result overview() {
        long me = StpUtil.getLoginIdAsLong();
        releaseExpired();

        List<Map<String, Object>> thrown = jdbc.sql(SELECT_BOTTLE + """
                        WHERE bt.sender_id = :me AND bt.status <> 'WITHDRAWN'
                        ORDER BY (bt.status = 'REPLIED' AND bt.reply_seen = 0 AND NOT EXISTS
                          (SELECT 1 FROM bottle_touch t WHERE t.user_id = :me AND t.bottle_id = bt.id AND t.kind = 'REPORT')) DESC,
                          COALESCE(bt.reply_at, bt.create_time) DESC, bt.id DESC LIMIT :limit
                        """)
                .param("me", me).param("limit", LIST_LIMIT).query().listOfRows();
        List<Long> reportedReplies = jdbc.sql("""
                        SELECT bottle_id FROM bottle_touch WHERE user_id = :me AND kind = 'REPORT'
                        """)
                .param("me", me).query(Long.class).list();

        List<Map<String, Object>> found = jdbc.sql(SELECT_BOTTLE + """
                        WHERE bt.finder_id = :me AND bt.status = 'REPLIED'
                        ORDER BY bt.reply_at DESC, bt.id DESC LIMIT :limit
                        """)
                .param("me", me).param("limit", LIST_LIMIT).query().listOfRows();

        Map<String, Object> holding = jdbc.sql(SELECT_BOTTLE + " WHERE bt.finder_id = :me AND bt.status = 'HELD'")
                .param("me", me).query().listOfRows().stream().findFirst().orElse(null);

        List<Long> fresh = thrown.stream().filter(row -> isFresh(row, reportedReplies))
                .map(row -> asLong(row.get("id"))).toList();
        if (!fresh.isEmpty()) {
            jdbc.sql("UPDATE bottle SET reply_seen = 1 WHERE sender_id = :me AND status = 'REPLIED' AND id IN (:ids)")
                    .param("me", me).param("ids", fresh).update();
        }

        Map<String, Object> today = new LinkedHashMap<>();
        today.put("thrown", thrownToday(me));
        today.put("picked", pickedToday(me));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("limits", limits());
        data.put("today", today);
        data.put("inLake", jdbc.sql("SELECT COUNT(*) FROM bottle bt JOIN book b ON b.id = bt.book_id AND b.is_deleted = 0 "
                        + "WHERE " + AVAILABLE)
                .param("me", me).query(Long.class).single());
        data.put("holding", holding == null ? null : view(holding, me, reportedReplies));
        data.put("thrown", thrown.stream().map(row -> view(row, me, reportedReplies)).toList());
        data.put("found", found.stream().map(row -> view(row, me, reportedReplies)).toList());
        data.put("freshReplies", fresh.size());
        return Result.success(data);
    }

    /** POST /api/bottles {bookId, quote, note}：把一句书摘装进瓶子扔进湖里。 */
    @PostMapping
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result throwBottle(@RequestBody ThrowRequest request) {
        long me = StpUtil.getLoginIdAsLong();
        if (request == null || request.bookId() == null) {
            throw new ApiException(400, "先选一本书");
        }
        String quote = cleanQuote(request.quote());
        String note = cleanLine(request.note(), NOTE_MAX, "附言");
        if (quote == null) {
            throw new ApiException(400, "瓶子里还没有书摘");
        }
        Long bookId = parseId(request.bookId());
        lockReader(me);
        boolean bookExists = jdbc.sql("SELECT COUNT(*) FROM book WHERE id = :id AND is_deleted = 0")
                .param("id", bookId).query(Long.class).single() > 0;
        if (!bookExists) {
            throw new ApiException(404, "这本书不在湖边了");
        }
        if (thrownToday(me) >= THROW_PER_DAY) {
            throw new ApiException(429, "今天已经扔了 " + THROW_PER_DAY + " 个瓶子，明天再来吧");
        }

        jdbc.sql("INSERT INTO bottle (sender_id, book_id, quote, note) VALUES (:me, :book, :quote, :note)")
                .param("me", me).param("book", bookId).param("quote", quote).param("note", note)
                .update();
        Long id = jdbc.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
        return Result.success(view(load(id), me, List.of()));
    }

    /** POST /api/bottles/pick：从湖里随机捞一个别人扔的瓶子。 */
    @PostMapping("/pick")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result pick() {
        long me = StpUtil.getLoginIdAsLong();
        lockReader(me);
        releaseExpired();
        boolean holding = jdbc.sql("SELECT COUNT(*) FROM bottle WHERE finder_id = :me AND status = 'HELD'")
                .param("me", me).query(Long.class).single() > 0;
        if (holding) {
            throw new ApiException(409, "手里还有一个瓶子没回呢，回一句或者放回湖里再捞");
        }
        if (pickedToday(me) >= PICK_PER_DAY) {
            throw new ApiException(429, "今天已经捞了 " + PICK_PER_DAY + " 个瓶子，明天再来吧");
        }

        // 两个人同时捞到同一个瓶子时，只有先更新成功的那位拿到，另一位再捞一次。
        for (int attempt = 0; attempt < 3; attempt++) {
            Long id = jdbc.sql("SELECT bt.id FROM bottle bt JOIN book b ON b.id = bt.book_id AND b.is_deleted = 0 "
                            + "WHERE " + AVAILABLE + " ORDER BY RAND() LIMIT 1")
                    .param("me", me).query(Long.class).optional().orElse(null);
            if (id == null) {
                throw new ApiException(404, "湖面上暂时没有漂来的瓶子");
            }
            int updated = jdbc.sql("""
                            UPDATE bottle SET status = 'HELD', finder_id = :me, found_at = NOW()
                            WHERE id = :id AND status = 'DRIFTING' AND sender_id <> :me
                            """)
                    .param("me", me).param("id", id).update();
            if (updated == 1) {
                jdbc.sql("INSERT INTO bottle_pick (user_id, bottle_id, picked_at) SELECT finder_id, id, found_at FROM bottle WHERE id = :id")
                        .param("id", id).update();
                return Result.success(view(load(id), me, List.of()));
            }
        }
        throw new ApiException(409, "刚刚有人捞起了这只瓶子，再捞一次吧");
    }

    /** POST /api/bottles/{id}/reply {reply}：给捞到的瓶子回一句话。 */
    @PostMapping("/{id:\\d+}/reply")
    @Transactional
    public Result reply(@PathVariable Long id, @RequestBody ReplyRequest request) {
        long me = StpUtil.getLoginIdAsLong();
        String reply = cleanLine(request == null ? null : request.reply(), REPLY_MAX, "回信");
        if (reply == null) {
            throw new ApiException(400, "回信还空着");
        }
        int updated = jdbc.sql("""
                        UPDATE bottle SET status = 'REPLIED', reply = :reply, reply_at = NOW(), reply_seen = 0
                        WHERE id = :id AND finder_id = :me AND status = 'HELD'
                          AND found_at > NOW() - INTERVAL :days DAY
                        """)
                .param("reply", reply).param("id", id).param("me", me).param("days", HOLD_DAYS).update();
        if (updated == 0) {
            throw new ApiException(404, "这个瓶子已经不在你手里了");
        }
        return Result.success(view(load(id), me, List.of()));
    }

    /** POST /api/bottles/{id}/release：不想回，把瓶子放回湖里，它不会再漂回来。 */
    @PostMapping("/{id:\\d+}/release")
    @Transactional
    public Result release(@PathVariable Long id) {
        long me = StpUtil.getLoginIdAsLong();
        int updated = jdbc.sql("""
                        UPDATE bottle SET status = 'DRIFTING', finder_id = NULL, found_at = NULL
                        WHERE id = :id AND finder_id = :me AND status = 'HELD'
                          AND found_at > NOW() - INTERVAL :days DAY
                        """)
                .param("id", id).param("me", me).param("days", HOLD_DAYS).update();
        if (updated == 0) {
            throw new ApiException(404, "这个瓶子已经不在你手里了");
        }
        touch(id, me, "PASS", null);
        return Result.success();
    }

    /**
     * POST /api/bottles/{id}/report {reason}：举报。
     * 捞到瓶子的人举报书摘，瓶子离开他手里；投放者举报回信，回信从他那里隐藏。
     * 同一个瓶子被举报 {@value #HIDE_AFTER_REPORTS} 次就先收起来，等管理员看过再说。
     */
    @PostMapping("/{id:\\d+}/report")
    @Transactional
    public Result report(@PathVariable Long id, @RequestBody(required = false) ReportRequest request) {
        long me = StpUtil.getLoginIdAsLong();
        String reason = cleanLine(request == null ? null : request.reason(), REASON_MAX, "举报理由");
        Map<String, Object> bottle = jdbc.sql("""
                        SELECT sender_id, finder_id, CASE WHEN status = 'HELD' AND found_at <= NOW() - INTERVAL :days DAY
                               THEN 'EXPIRED' ELSE status END AS status
                        FROM bottle WHERE id = :id FOR UPDATE
                        """)
                .param("id", id).param("days", HOLD_DAYS).query().listOfRows().stream().findFirst().orElse(null);
        if (bottle == null) {
            throw new ApiException(404, "瓶子不存在");
        }
        String status = (String) bottle.get("status");
        if ("EXPIRED".equals(status) && Long.valueOf(me).equals(asLong(bottle.get("finder_id")))) {
            throw new ApiException(404, "这个瓶子已经不在你手里了");
        }
        boolean finder = "HELD".equals(status) && Long.valueOf(me).equals(asLong(bottle.get("finder_id")));
        boolean senderOfReply = "REPLIED".equals(status) && Long.valueOf(me).equals(asLong(bottle.get("sender_id")));
        if (!finder && !senderOfReply) {
            throw new ApiException(403, "只能举报漂到你手里的瓶子或收到的回信");
        }
        boolean already = jdbc.sql("SELECT COUNT(*) FROM bottle_touch WHERE bottle_id = :id AND user_id = :me AND kind = 'REPORT'")
                .param("id", id).param("me", me).query(Long.class).single() > 0;
        if (already) {
            throw new ApiException(409, "已经举报过了");
        }

        jdbc.sql("DELETE FROM bottle_touch WHERE bottle_id = :id AND user_id = :me").param("id", id).param("me", me).update();
        touch(id, me, "REPORT", reason);
        jdbc.sql("UPDATE bottle SET report_count = report_count + 1 WHERE id = :id").param("id", id).update();
        if (finder) {
            jdbc.sql("""
                            UPDATE bottle SET finder_id = NULL, found_at = NULL,
                              status = IF(report_count >= :limit, 'HIDDEN', 'DRIFTING')
                            WHERE id = :id
                            """)
                    .param("limit", HIDE_AFTER_REPORTS).param("id", id).update();
        } else {
            jdbc.sql("UPDATE bottle SET status = 'HIDDEN' WHERE id = :id AND report_count >= :limit")
                    .param("id", id).param("limit", HIDE_AFTER_REPORTS).update();
        }
        return Result.success();
    }

    /** DELETE /api/bottles/{id}：投放者收回还在漂的瓶子。 */
    @DeleteMapping("/{id:\\d+}")
    @Transactional
    public Result withdraw(@PathVariable Long id) {
        long me = StpUtil.getLoginIdAsLong();
        int updated = jdbc.sql("""
                        UPDATE bottle SET status = 'WITHDRAWN'
                        WHERE id = :id AND sender_id = :me AND status IN ('DRIFTING', 'HIDDEN') AND reply IS NULL
                        """)
                .param("id", id).param("me", me).update();
        if (updated == 0) {
            String status = jdbc.sql("SELECT status FROM bottle WHERE id = :id AND sender_id = :me")
                    .param("id", id).param("me", me).query(String.class).optional().orElse(null);
            if (status == null) {
                throw new ApiException(404, "瓶子不存在");
            }
            throw new ApiException(409, "HELD".equals(status) || "REPLIED".equals(status)
                    ? "瓶子已经被人捞起来了，收不回了" : "这个瓶子现在收不回了");
        }
        return Result.success();
    }

    /* ---------------- 管理员 ---------------- */

    /** GET /api/bottles/admin?filter=reported|all&page=1&size=10：漂流瓶管理，被举报的排在前面。 */
    @GetMapping("/admin")
    @Transactional(readOnly = true)
    public Result adminList(@RequestParam(defaultValue = "reported") String filter,
                            @RequestParam(defaultValue = "1") int page,
                            @RequestParam(defaultValue = "10") int size) {
        StpUtil.checkRole("ADMIN");
        int pageSize = Math.max(1, Math.min(size, 50));
        int pageNo = Math.max(1, page);
        String where = "reported".equals(filter)
                ? " WHERE bt.report_count > 0 AND bt.status NOT IN ('REMOVED', 'WITHDRAWN')"
                : " WHERE bt.status <> 'WITHDRAWN'";
        long total = jdbc.sql("SELECT COUNT(*) FROM bottle bt" + where).query(Long.class).single();
        List<Map<String, Object>> rows = jdbc.sql(SELECT_BOTTLE + where
                        + " ORDER BY bt.report_count > 0 DESC, bt.update_time DESC, bt.id DESC LIMIT :size OFFSET :offset")
                .param("size", pageSize).param("offset", (long) (pageNo - 1) * pageSize).query().listOfRows();

        Map<Long, List<Map<String, Object>>> reportsByBottle = new HashMap<>();
        if (!rows.isEmpty()) {
            List<Long> ids = rows.stream().map(row -> asLong(row.get("id"))).toList();
            var reports = jdbc.sql("""
                            SELECT t.bottle_id, t.reason, u.username, t.create_time AS time,
                                   IF(t.user_id = bt.sender_id, 'REPLY', 'QUOTE') AS target
                            FROM bottle_touch t
                            JOIN bottle bt ON bt.id = t.bottle_id
                            LEFT JOIN `user` u ON u.id = t.user_id
                            WHERE t.bottle_id IN (:ids) AND t.kind = 'REPORT' ORDER BY t.id
                            """)
                    .param("ids", ids).query().listOfRows();
            for (var report : reports) {
                Long bottle = asLong(report.remove("bottle_id"));
                reportsByBottle.computeIfAbsent(bottle, unused -> new ArrayList<>()).add(report);
            }
        }
        var records = rows.stream().map(row -> {
            Map<String, Object> item = adminView(row);
            item.put("reports", reportsByBottle.getOrDefault(asLong(row.get("id")), List.of()));
            return item;
        }).toList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("records", records);
        data.put("total", total);
        data.put("pages", (total + pageSize - 1) / pageSize);
        data.put("current", pageNo);
        data.put("size", pageSize);
        return Result.success(data);
    }

    /** POST /api/bottles/admin/{id}/remove：下架整只瓶子，谁也看不到了。 */
    @PostMapping("/admin/{id:\\d+}/remove")
    public Result adminRemove(@PathVariable Long id) {
        StpUtil.checkRole("ADMIN");
        requireUpdated(jdbc.sql("UPDATE bottle SET status = 'REMOVED' WHERE id = :id AND status <> 'WITHDRAWN'")
                .param("id", id).update());
        return Result.success();
    }

    /** POST /api/bottles/admin/{id}/drop-reply：只删掉回信，瓶子重新漂走，回信的人不会再捞到它。 */
    @PostMapping("/admin/{id:\\d+}/drop-reply")
    @Transactional
    public Result adminDropReply(@PathVariable Long id) {
        StpUtil.checkRole("ADMIN");
        var bottle = jdbc.sql("""
                        SELECT sender_id, finder_id FROM bottle WHERE id = :id
                        AND status IN ('REPLIED', 'HIDDEN') AND reply IS NOT NULL FOR UPDATE
                        """).param("id", id).query().listOfRows().stream().findFirst();
        if (bottle.isEmpty()) {
            throw new ApiException(409, "瓶子状态已变化，当前没有可删除的回信");
        }
        var row = bottle.get();
        // 只有投放者可以举报回信。其他读者对书摘的举报仍需单独处理。
        jdbc.sql("DELETE FROM bottle_touch WHERE bottle_id = :id AND user_id = :sender AND kind = 'REPORT'")
                .param("id", id).param("sender", row.get("sender_id")).update();
        long reports = jdbc.sql("SELECT COUNT(*) FROM bottle_touch WHERE bottle_id = :id AND kind = 'REPORT'")
                .param("id", id).query(Long.class).single();
        jdbc.sql("""
                        UPDATE bottle SET status = :status, finder_id = NULL, found_at = NULL,
                          reply = NULL, reply_at = NULL, reply_seen = 0, report_count = :reports
                        WHERE id = :id
                        """)
                .param("status", reports >= HIDE_AFTER_REPORTS ? "HIDDEN" : "DRIFTING").param("reports", reports)
                .param("id", id).update();
        Long finderId = asLong(row.get("finder_id"));
        if (finderId != null) {
            touch(id, finderId, "GONE", null);
        }
        return Result.success();
    }

    /** POST /api/bottles/admin/{id}/restore：看过没问题，清掉举报，被收起或下架的瓶子回到湖里。 */
    @PostMapping("/admin/{id:\\d+}/restore")
    @Transactional
    public Result adminRestore(@PathVariable Long id) {
        StpUtil.checkRole("ADMIN");
        requireUpdated(jdbc.sql("""
                        UPDATE bottle SET report_count = 0,
                          finder_id = CASE WHEN status IN ('HIDDEN', 'REMOVED') AND reply IS NULL THEN NULL ELSE finder_id END,
                          found_at = CASE WHEN status IN ('HIDDEN', 'REMOVED') AND reply IS NULL THEN NULL ELSE found_at END,
                          status = CASE
                            WHEN status NOT IN ('HIDDEN', 'REMOVED') THEN status
                            WHEN reply IS NOT NULL THEN 'REPLIED'
                            ELSE 'DRIFTING' END
                        WHERE id = :id AND status <> 'WITHDRAWN'
                        """)
                .param("id", id).update());
        // 举报过的人仍然不会再捞到它（举报记录改成「放回」）
        jdbc.sql("UPDATE bottle_touch SET kind = 'PASS' WHERE bottle_id = :id AND kind = 'REPORT'").param("id", id).update();
        return Result.success();
    }

    /* ---------------- 工具 ---------------- */

    /** 能漂到「我」手里的瓶子：在漂、不是我扔的、我从没捞过。 */
    private static final String AVAILABLE = """
            bt.status = 'DRIFTING' AND bt.sender_id <> :me
            AND NOT EXISTS (SELECT 1 FROM bottle_pick p WHERE p.bottle_id = bt.id AND p.user_id = :me)
            """;

    /** 捞取记录独立保留，过期后可以直接把瓶子放回湖里。 */
    private void releaseExpired() {
        jdbc.sql("""
                        UPDATE bottle SET status = 'DRIFTING', finder_id = NULL, found_at = NULL
                        WHERE status = 'HELD' AND found_at <= NOW() - INTERVAL :days DAY
                        """)
                .param("days", HOLD_DAYS).update();
    }

    /** Serialize this reader's quota check and acquisition across tabs and server instances. */
    private void lockReader(long me) {
        jdbc.sql("SELECT id FROM `user` WHERE id = :me AND is_deleted = 0 FOR UPDATE")
                .param("me", me).query(Long.class).optional().orElseThrow(() -> new ApiException(404, "读者不存在"));
    }

    private long thrownToday(long me) {
        return jdbc.sql("SELECT COUNT(*) FROM bottle WHERE sender_id = :me AND create_time >= CURDATE()")
                .param("me", me).query(Long.class).single();
    }

    private long pickedToday(long me) {
        return jdbc.sql("SELECT COUNT(*) FROM bottle_pick WHERE user_id = :me AND picked_at >= CURDATE()")
                .param("me", me).query(Long.class).single();
    }

    private void touch(long bottleId, long userId, String kind, String reason) {
        jdbc.sql("INSERT IGNORE INTO bottle_touch (bottle_id, user_id, kind, reason) VALUES (:bottle, :user, :kind, :reason)")
                .param("bottle", bottleId).param("user", userId).param("kind", kind).param("reason", reason)
                .update();
    }

    private Map<String, Object> load(long id) {
        return jdbc.sql(SELECT_BOTTLE + " WHERE bt.id = :id").param("id", id).query().singleRow();
    }

    private static boolean isFresh(Map<String, Object> row, List<Long> reportedReplies) {
        return "REPLIED".equals(row.get("status")) && asLong(row.get("reply_seen")) == 0
                && !reportedReplies.contains(asLong(row.get("id")));
    }

    /**
     * 给读者看的瓶子。投放者只在收到回信后才知道是谁捞到的；
     * 被下架、被收起的瓶子不显示书摘之外的回信。
     */
    private Map<String, Object> view(Map<String, Object> row, long me, List<Long> reportedReplies) {
        long id = asLong(row.get("id"));
        String status = (String) row.get("status");
        boolean mine = Long.valueOf(me).equals(asLong(row.get("sender_id")));
        boolean replyReported = mine && reportedReplies.contains(id);

        Map<String, Object> book = new LinkedHashMap<>();
        book.put("id", String.valueOf(row.get("book_id")));
        book.put("title", row.get("book_title"));
        book.put("author", row.get("book_author"));
        book.put("removed", asLong(row.get("book_deleted")) != 0);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", String.valueOf(id));
        data.put("book", book);
        data.put("quote", row.get("quote"));
        data.put("note", row.get("note"));
        data.put("status", status);
        data.put("mine", mine);
        data.put("sender", reader(row.get("sender_id"), row.get("sender_name")));
        boolean showReply = "REPLIED".equals(status) && !replyReported;
        data.put("finder", !mine || showReply ? reader(row.get("finder_id"), row.get("finder_name")) : null);
        data.put("reply", showReply ? row.get("reply") : null);
        data.put("replyReported", replyReported);
        data.put("replyAt", showReply ? row.get("reply_at") : null);
        data.put("foundAt", row.get("found_at"));
        data.put("createTime", row.get("create_time"));
        data.put("fresh", mine && isFresh(row, reportedReplies));
        return data;
    }

    private Map<String, Object> adminView(Map<String, Object> row) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", String.valueOf(row.get("id")));
        data.put("bookId", String.valueOf(row.get("book_id")));
        data.put("bookTitle", row.get("book_title"));
        data.put("quote", row.get("quote"));
        data.put("note", row.get("note"));
        data.put("reply", row.get("reply"));
        data.put("status", row.get("status"));
        data.put("reportCount", row.get("report_count"));
        data.put("sender", reader(row.get("sender_id"), row.get("sender_name")));
        data.put("finder", reader(row.get("finder_id"), row.get("finder_name")));
        data.put("createTime", row.get("create_time"));
        return data;
    }

    private static Map<String, Object> reader(Object id, Object name) {
        if (id == null) {
            return null;
        }
        Map<String, Object> reader = new LinkedHashMap<>();
        reader.put("id", String.valueOf(id));
        reader.put("username", name == null ? "已注销的读者" : name);
        return reader;
    }

    private static Map<String, Object> limits() {
        Map<String, Object> limits = new LinkedHashMap<>();
        limits.put("throwPerDay", THROW_PER_DAY);
        limits.put("pickPerDay", PICK_PER_DAY);
        limits.put("quoteMax", QUOTE_MAX);
        limits.put("noteMax", NOTE_MAX);
        limits.put("replyMax", REPLY_MAX);
        limits.put("holdDays", HOLD_DAYS);
        return limits;
    }

    /** 书摘：保留换行（最多 4 行），去掉首尾空白。空字符串返回 null。 */
    static String cleanQuote(String value) {
        if (value == null) {
            return null;
        }
        String text = value.replace("\r\n", "\n").replace('\r', '\n').strip()
                .replaceAll("[ \\t\\u3000]+", " ")
                .replaceAll("\\n{2,}", "\n");
        if (text.isEmpty()) {
            return null;
        }
        if (text.chars().filter(ch -> ch == '\n').count() > 3) {
            throw new ApiException(400, "书摘最多 4 行");
        }
        check(text, QUOTE_MAX, "书摘", true);
        return text;
    }

    /** 一行字：附言、回信、举报理由。换行会被并成空格。空字符串返回 null。 */
    static String cleanLine(String value, int max, String label) {
        if (value == null) {
            return null;
        }
        String text = value.replaceAll("[\\s\\u3000]+", " ").strip();
        if (text.isEmpty()) {
            return null;
        }
        check(text, max, label, false);
        return text;
    }

    private static void check(String text, int max, String label, boolean allowNewline) {
        if (text.codePointCount(0, text.length()) > max) {
            throw new ApiException(400, label + "最多 " + max + " 个字");
        }
        if (text.codePoints().anyMatch(cp -> Character.isISOControl(cp) && !(allowNewline && cp == '\n'))) {
            throw new ApiException(400, label + "里有无法显示的字符");
        }
        if (LINK.matcher(text).find()) {
            throw new ApiException(400, label + "里不能放链接");
        }
    }

    private static void requireUpdated(int updated) {
        if (updated == 0) {
            throw new ApiException(404, "瓶子不存在");
        }
    }

    private static Long parseId(String value) {
        try {
            return Long.parseLong(value.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(400, "书的编号不对");
        }
    }

    private static Long asLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    public record ThrowRequest(String bookId, String quote, String note) {
    }

    public record ReplyRequest(String reply) {
    }

    public record ReportRequest(String reason) {
    }
}
