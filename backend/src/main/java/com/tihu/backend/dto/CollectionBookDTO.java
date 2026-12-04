package com.tihu.backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.tihu.backend.entity.Book;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 收藏列表返回对象
 */
@Data
public class CollectionBookDTO {
    private Long id;
    private Long bookId;
    private String status;
    private String cover;
    private String owner;
    private String username;
    private String title;
    private String author;
    private String description;
    private List<String> tags;
    private Double averageScore;
    private Double avgScore;
    private Integer ratingCount;
    private Book bookInfo;
    private RatingStats ratings;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime collectedAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime collectTime;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime collectionTime;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime time;
}

