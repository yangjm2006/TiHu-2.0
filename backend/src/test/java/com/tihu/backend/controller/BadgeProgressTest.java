package com.tihu.backend.controller;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BadgeProgressTest {
    @Test
    void repeatedTagsTrimTheRunAndUntaggedBooksBreakIt() {
        List<BadgeController.Read> reads = LongStream.rangeClosed(1, 7)
                .mapToObj(id -> new BadgeController.Read(id, LocalDateTime.of(2026, 1, (int) id, 12, 0))).toList();
        Map<Long, Set<Long>> tags = Map.of(
                1L, Set.of(1L, 2L), 2L, Set.of(3L), 3L, Set.of(2L), 4L, Set.of(4L),
                6L, Set.of(5L), 7L, Set.of(6L));
        assertEquals(3, BadgeController.longestDisjointRun(reads, tags));
    }
}
