package com.tihu.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.dto.CollectionBookDTO;
import com.tihu.backend.entity.Book;
import com.tihu.backend.entity.Collection;
import com.tihu.backend.entity.User;
import com.tihu.backend.mapper.BookMapper;
import com.tihu.backend.mapper.CollectionMapper;
import com.tihu.backend.service.CollectionService;
import com.tihu.backend.service.LakeFishKinds;
import com.tihu.backend.service.BookService;
import com.tihu.backend.mapper.UserMapper;
import com.tihu.backend.service.RatingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CollectionServiceImpl extends ServiceImpl<CollectionMapper, Collection> implements CollectionService {

    @Autowired
    private BookService bookService;

    @Autowired
    private BookMapper bookMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private RatingService ratingService;

    @Autowired
    private LakeFishKinds lakeFishKinds;

    public static final String STATUS_WANT = "WANT";
    public static final List<String> STATUSES = List.of(STATUS_WANT, "READING", "READ");

    @Override
    @Transactional
    public void collectBook(Long userId, Long bookId) {
        collectBook(userId, bookId, null);
    }

    @Override
    @Transactional
    public void collectBook(Long userId, Long bookId, String status) {
        String requested = normalizeStatus(status);
        if (bookMapper.shareActiveBook(bookId) == null) {
            throw new ApiException(404, "图书不存在");
        }
        baseMapper.saveReadingStatus(userId, bookId, requested);
        if ("READ".equals(requested)) {
            lakeFishKinds.ensure(userId, bookId);
        }
    }

    @Override
    public void uncollectBook(Long userId, Long bookId) {
        this.remove(new LambdaQueryWrapper<Collection>().eq(Collection::getUserId, userId).eq(Collection::getBookId, bookId));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CollectionBookDTO> getUserCollections(Long userId, int pageNum, int pageSize) {
        return getUserCollections(userId, pageNum, pageSize, null);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CollectionBookDTO> getUserCollections(Long userId, int pageNum, int pageSize, String status) {
        int safePageSize = pageSize <= 0 ? 10 : Math.min(pageSize, 100);
        String filter = normalizeStatus(status);
        Page<Collection> page = this.page(
                new Page<>(Math.max(1, pageNum), safePageSize),
                new LambdaQueryWrapper<Collection>()
                        .eq(Collection::getUserId, userId)
                        .eq(filter != null, Collection::getStatus, filter)
                        .exists("SELECT 1 FROM book b WHERE b.id = `collection`.book_id AND b.is_deleted = 0")
                        .orderByDesc(Collection::getCreateTime)
                        .orderByDesc(Collection::getId)
        );

        List<CollectionBookDTO> records = new ArrayList<>();
        var bookIds = page.getRecords().stream().map(Collection::getBookId).toList();
        var books = bookService.getBooksWithTags(bookIds).stream().collect(Collectors.toMap(Book::getId, Function.identity()));
        var ratings = ratingService.getRatingStats(bookIds, userId);
        User user = bookIds.isEmpty() ? null : userMapper.selectOne(new LambdaQueryWrapper<User>()
                .select(User::getUsername).eq(User::getId, userId));
        String username = user == null ? null : user.getUsername();

        for (Collection collection : page.getRecords()) {
            Book book = books.get(collection.getBookId());
            if (book == null) {
                continue;
            }
            var stats = ratings.get(book.getId());
            CollectionBookDTO dto = new CollectionBookDTO();
            dto.setId(collection.getBookId());
            dto.setBookId(collection.getBookId());
            dto.setStatus(collection.getStatus() == null ? STATUS_WANT : collection.getStatus());
            dto.setOwner(username);
            dto.setUsername(username);
            dto.setCreateTime(collection.getCreateTime());
            dto.setCollectedAt(collection.getCreateTime());
            dto.setCollectTime(collection.getCreateTime());
            dto.setCollectionTime(collection.getCreateTime());
            dto.setCreatedAt(collection.getCreateTime());
            dto.setTime(collection.getCreateTime());

            dto.setBookInfo(book);
            dto.setRatings(stats);
            dto.setTitle(book.getTitle());
            dto.setAuthor(book.getAuthor());
            dto.setDescription(book.getDescription());
            dto.setTags(book.getTags());
            dto.setAverageScore(book.getAvgRating());
            dto.setCover(book.getCover());
            dto.setAvgScore(stats.avgScore());
            dto.setRatingCount(stats.ratingCount());
            records.add(dto);
        }

        Page<CollectionBookDTO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(records);
        return result;
    }

    @Override
    public boolean isCollected(Long userId, Long bookId) {
        return this.getOne(new LambdaQueryWrapper<Collection>().eq(Collection::getUserId, userId).eq(Collection::getBookId, bookId)) != null;
    }

    @Override
    public String getStatus(Long userId, Long bookId) {
        Collection collection = this.getOne(new LambdaQueryWrapper<Collection>()
                .eq(Collection::getUserId, userId).eq(Collection::getBookId, bookId));
        if (collection == null) {
            return null;
        }
        return collection.getStatus() == null ? STATUS_WANT : collection.getStatus();
    }

    @Override
    public Map<String, Long> countByStatus(Long userId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        STATUSES.forEach(status -> counts.put(status, 0L));
        List<Map<String, Object>> rows = this.listMaps(new QueryWrapper<Collection>()
                .select("status", "COUNT(*) AS total")
                .eq("user_id", userId)
                .exists("SELECT 1 FROM book b WHERE b.id = `collection`.book_id AND b.is_deleted = 0")
                .groupBy("status"));
        for (Map<String, Object> row : rows) {
            Object status = row.getOrDefault("status", row.get("STATUS"));
            Object total = row.getOrDefault("total", row.get("TOTAL"));
            if (status != null && counts.containsKey(status.toString()) && total instanceof Number number) {
                counts.put(status.toString(), number.longValue());
            }
        }
        return counts;
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String value = status.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(value)) {
            throw new ApiException(400, "阅读状态只能是 WANT、READING 或 READ");
        }
        return value;
    }
}
