package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tihu.backend.common.PageData;
import com.tihu.backend.common.Result;
import com.tihu.backend.dto.CollectionBookDTO;
import com.tihu.backend.service.CollectionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * 收藏相关接口
 */
@RestController
@RequestMapping("/api/collections")
public class CollectionController {

    @Autowired
    private CollectionService collectionService;

    /**
     * 收藏图书并设置阅读状态
     * POST /api/collections?bookId=xxx&status=WANT|READING|READ
     * 不带 status 时新收藏记为想读，已收藏的保留原状态。
     */
    @PostMapping
    public Result collectBook(@RequestParam Long bookId, @RequestParam(required = false) String status) {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        collectionService.collectBook(userId, bookId, status);
        return Result.success();
    }

    /**
     * 取消收藏
     * DELETE /api/collections?bookId=xxx
     */
    @DeleteMapping
    public Result uncollectBook(@RequestParam Long bookId) {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        collectionService.uncollectBook(userId, bookId);
        return Result.success();
    }

    /**
     * 获取我的收藏列表，可按阅读状态筛选
     * GET /api/collections?page=1&size=10&status=READING
     */
    @GetMapping
    public Result getMyCollections(@RequestParam(defaultValue = "1") int page,
                                   @RequestParam(defaultValue = "10") int size,
                                   @RequestParam(required = false) String status) {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        Page<CollectionBookDTO> collections = collectionService.getUserCollections(userId, page, size, status);
        return Result.success(PageData.of(collections));
    }

    /**
     * 各阅读状态的图书数
     * GET /api/collections/counts
     */
    @GetMapping("/counts")
    public Result countByStatus() {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        return Result.success(collectionService.countByStatus(userId));
    }

    /**
     * 检查是否已收藏
     * GET /api/collections/check?bookId=xxx
     */
    @GetMapping("/check")
    public Result checkCollected(@RequestParam Long bookId) {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        String status = collectionService.getStatus(userId, bookId);

        Map<String, Object> data = new HashMap<>();
        data.put("collected", status != null);
        data.put("status", status);
        return Result.success(data);
    }
}

