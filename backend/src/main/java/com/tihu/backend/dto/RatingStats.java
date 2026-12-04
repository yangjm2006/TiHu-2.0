package com.tihu.backend.dto;

import java.util.Map;

public record RatingStats(double avgScore, int ratingCount, Map<Integer, Long> distribution, Integer myScore) {}
