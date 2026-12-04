package com.tihu.backend.service.impl;

import com.tihu.backend.common.ApiException;
import com.tihu.backend.entity.Book;
import com.tihu.backend.mapper.RatingMapper;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CatalogConsistencyTest {
    @Test
    void shelfRatingsKeepEachBooksVotesAndPersonalScoreSeparate() {
        var stats = RatingServiceImpl.summarizeRatings(List.of(1L, 2L, 3L), List.of(
                new RatingMapper.ScoreBucket(1L, 4, 2L, null),
                new RatingMapper.ScoreBucket(1L, 10, 1L, 10),
                new RatingMapper.ScoreBucket(2L, 8, 1L, null)));
        var first = stats.get(1L);
        assertEquals(6.0, first.avgScore());
        assertEquals(3, first.ratingCount());
        assertEquals(10, first.myScore());
        assertEquals(2L, first.distribution().get(4));
        assertNull(stats.get(2L).myScore());
        assertEquals(10, stats.get(3L).distribution().size());
        assertEquals(0, stats.get(3L).ratingCount());
    }

    @Test
    void bookEditsCannotOverwriteRatingAndLifecycleFieldsFromAnOldResponse() {
        var book = JsonMapper.builder().build().readValue("""
                {"title":"新书名","id":9,"averageScore":3.1,"ratingCount":6,"isDeleted":1}
                """, Book.class);
        assertEquals("新书名", book.getTitle());
        assertNull(book.getId());
        assertNull(book.getAvgRating());
        assertNull(book.getRatingCount());
        assertNull(book.getIsDeleted());
    }

    @Test
    void invalidVisibilityDoesNotCreateAPublicListOrPublishAPrivateOne() {
        var lists = new BookListServiceImpl();
        assertEquals(400, assertThrows(ApiException.class, () ->
                lists.createBookList(1L, "我的书单", null, null, "PRIVTE", null)).getCode());
        assertEquals(400, assertThrows(ApiException.class, () ->
                lists.updateVisibility(1L, 1L, null, null)).getCode());
    }
}
