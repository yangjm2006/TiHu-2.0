package com.tihu.backend.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tihu.backend.dto.CollectionBookDTO;
import com.tihu.backend.entity.Collection;

import java.util.Map;

/**
 * 收藏Service
 */
public interface CollectionService extends IService<Collection> {
    /**
     * 收藏图书
     */
    void collectBook(Long userId, Long bookId);

    /**
     * 放入书架并设置阅读状态（WANT/READING/READ）；已在书架时只更新状态
     */
    void collectBook(Long userId, Long bookId, String status);

    /**
     * 取消收藏
     */
    void uncollectBook(Long userId, Long bookId);

    /**
     * 获取用户收藏列表
     */
    Page<CollectionBookDTO> getUserCollections(Long userId, int pageNum, int pageSize);

    /**
     * 按阅读状态获取用户书架，status 为空时返回全部
     */
    Page<CollectionBookDTO> getUserCollections(Long userId, int pageNum, int pageSize, String status);

    /**
     * 获取用户对某本书的阅读状态，未收藏返回 null
     */
    String getStatus(Long userId, Long bookId);

    /**
     * 统计用户书架上各阅读状态的图书数
     */
    Map<String, Long> countByStatus(Long userId);

    /**
     * 检查用户是否已收藏
     */
    boolean isCollected(Long userId, Long bookId);
}

