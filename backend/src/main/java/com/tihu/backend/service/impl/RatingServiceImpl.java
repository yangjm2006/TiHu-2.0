package com.tihu.backend.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.entity.Rating;
import com.tihu.backend.dto.RatingStats;
import com.tihu.backend.mapper.RatingMapper.ScoreBucket;
import com.tihu.backend.mapper.BookMapper;
import com.tihu.backend.mapper.RatingMapper;
import com.tihu.backend.service.RatingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class RatingServiceImpl extends ServiceImpl<RatingMapper, Rating> implements RatingService {

    @Autowired
    private BookMapper bookMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Rating submitRating(Long userId, Long bookId, Integer score) throws Exception {
        if (score == null || score < 1 || score > 10) {
            throw new ApiException(400, "评分必须在1-10之间");
        }
        
        // 同一本书的写入以图书行为锁，后提交的事务能看到前一次评分和统计。
        if (bookMapper.lockActiveBook(bookId) == null) {
            throw new ApiException(404, "图书不存在");
        }
        Rating existing = getUserRating(userId, bookId);
        if (existing != null) {
            if (score.equals(existing.getScore())) {
                return existing;
            }
            existing.setScore(score);
            this.updateById(existing);
            bookMapper.refreshRatingStats(bookId);
            return existing;
        }
        
        Rating rating = new Rating();
        rating.setUserId(userId);
        rating.setBookId(bookId);
        rating.setScore(score);
        this.save(rating);
        bookMapper.refreshRatingStats(bookId);
        return rating;
    }

    @Override
    public Rating getUserRating(Long userId, Long bookId) {
        return this.getOne(new LambdaQueryWrapper<Rating>().eq(Rating::getUserId, userId).eq(Rating::getBookId, bookId));
    }

    @Override
    public RatingStats getRatingStats(Long bookId) {
        Long viewer = StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : null;
        return getRatingStats(List.of(bookId), viewer).get(bookId);
    }

    @Override
    public Map<Long, RatingStats> getRatingStats(List<Long> bookIds, Long viewerId) {
        if (bookIds.isEmpty()) {
            return Map.of();
        }
        return summarizeRatings(bookIds, baseMapper.getRatingDistribution(bookIds, viewerId));
    }

    static Map<Long, RatingStats> summarizeRatings(List<Long> bookIds, List<ScoreBucket> buckets) {
        var byBook = buckets.stream().collect(Collectors.groupingBy(ScoreBucket::bookId));
        Map<Long, RatingStats> stats = new HashMap<>();
        for (Long id : bookIds) {
            stats.put(id, summarize(byBook.getOrDefault(id, List.of())));
        }
        return stats;
    }

    private static RatingStats summarize(List<ScoreBucket> buckets) {
        Map<Integer, Long> distribution = new HashMap<>();
        for (int score = 1; score <= 10; score++) {
            distribution.put(score, 0L);
        }
        int count = 0;
        long total = 0;
        Integer myScore = null;
        for (var bucket : buckets) {
            distribution.put(bucket.score(), bucket.votes());
            count += Math.toIntExact(bucket.votes());
            total += bucket.score() * bucket.votes();
            if (bucket.myScore() != null) {
                myScore = bucket.myScore();
            }
        }
        return new RatingStats(count == 0 ? 0.0 : (double) total / count, count, distribution, myScore);
    }
}
