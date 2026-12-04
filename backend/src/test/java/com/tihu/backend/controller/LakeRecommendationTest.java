package com.tihu.backend.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LakeRecommendationTest {
    @Test
    void dislikesReduceTheChanceWithoutRemovingTheBook() {
        double neutral = LakeController.recommendationWeight(8.0, 4, 0);
        double disliked = LakeController.recommendationWeight(8.0, 4, -1);
        assertTrue(disliked > 0 && disliked < neutral);
        assertTrue(LakeController.recommendationWeight(8.0, 4, 1) > neutral);
        assertTrue(LakeController.recommendationWeight(8.0, 4, -100) > 0);
    }

    @Test
    void unratedBooksHaveTheSameBaselineWithNullOrLegacyZeroAverage() {
        assertEquals(LakeController.recommendationWeight(null, 0, 0),
                LakeController.recommendationWeight(0.0, 0, 0));
    }
}
