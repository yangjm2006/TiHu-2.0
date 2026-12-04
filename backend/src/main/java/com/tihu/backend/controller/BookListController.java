package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tihu.backend.common.PageData;
import com.tihu.backend.common.Result;
import com.tihu.backend.service.BookListService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 书单相关接口
 */
@RestController
@RequestMapping("/api/book-lists")
public class BookListController {

    @Autowired
    private BookListService bookListService;

    /**
     * 创建书单
     * POST /api/book-lists
     */
    @PostMapping
    public Result createBookList(@RequestParam String title,
                                 @RequestParam(required = false) String description,
                                 @RequestParam(required = false) Boolean publicVisible,
                                 @RequestParam(required = false) String visibility,
                                 @RequestParam(required = false) Long initialBookId) throws Exception {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        Object bookList = bookListService.createBookList(userId, title, description, publicVisible, visibility, initialBookId);
        return Result.success(bookList);
    }

    /**
     * 获取我的书单列表
     * GET /api/book-lists?page=1&size=10
     */
    @GetMapping
    public Result getMyBookLists(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "10") int size) {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        Page<Object> result = bookListService.getVisibleBookLists(userId, Math.max(1, page), boundedPageSize(size));
        return Result.success(PageData.of(result));
    }

    @GetMapping("/mine")
    public Result getOwnedBookLists(@RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "10") int size) {
        return Result.success(PageData.of(bookListService.getUserBookLists(
                currentUserId(), Math.max(1, page), boundedPageSize(size))));
    }

    @GetMapping("/public")
    public Result getPublicBookLists(@RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "10") int size) {
        return Result.success(PageData.of(bookListService.getPublicBookLists(
                Math.max(1, page), boundedPageSize(size))));
    }

    @GetMapping("/public/{id}")
    public Result getPublicBookList(@PathVariable Long id) {
        return Result.success(bookListService.getPublicBookList(id));
    }

    @PutMapping("/{id}")
    public Result updateBookList(@PathVariable Long id, @RequestBody BookListUpdate input) {
        bookListService.updateDetails(id, currentUserId(), input.title(), input.description());
        return Result.success();
    }

    public record BookListUpdate(String title, String description) {}

    /**
     * 调整书单内图书顺序
     * PUT /api/book-lists/{id}/books/order  {"bookIds": ["3", "1", "2"]}
     */
    @PutMapping("/{id}/books/order")
    public Result reorderBooks(@PathVariable Long id, @RequestBody BookOrder input) {
        bookListService.reorderBooks(id, input == null ? null : input.bookIds(), currentUserId());
        return Result.success();
    }

    public record BookOrder(List<Long> bookIds) {}

    private Long currentUserId() {
        return Long.parseLong(StpUtil.getLoginId().toString());
    }

    private int boundedPageSize(int size) {
        return Math.max(1, Math.min(size, 100));
    }

    /**
     * 获取书单详情
     * GET /api/book-lists/{id}
     */
    @GetMapping("/{id}")
    public Result getBookListDetail(@PathVariable Long id) {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        Object detail = bookListService.getBookListDetail(id, userId);
        return Result.success(detail);
    }

    /**
     * 修改书单可见性
     * PUT /api/book-lists/{id}/visibility?publicVisible=false&visibility=PRIVATE
     */
    @PutMapping("/{id}/visibility")
    public Result updateVisibility(@PathVariable Long id,
                                   @RequestParam(required = false) Boolean publicVisible,
                                   @RequestParam(required = false) String visibility) throws Exception {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        bookListService.updateVisibility(id, userId, publicVisible, visibility);
        return Result.success();
    }

    /**
     * 向书单添加书籍
     * POST /api/book-lists/{id}/books?bookId=xxx 或 ?bookTitle=xxx
     */
    @PostMapping("/{id}/books")
    public Result addBookToList(@PathVariable Long id,
                                @RequestParam(required = false) Long bookId,
                                @RequestParam(required = false) String bookTitle) throws Exception {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        if (bookId != null) {
            bookListService.addBookToList(id, bookId, userId);
        } else {
            bookListService.addBookToListByTitle(id, bookTitle, userId);
        }
        return Result.success();
    }

    /**
     * 从书单移除书籍
     * DELETE /api/book-lists/{id}/books?bookId=xxx
     */
    @DeleteMapping("/{id}/books")
    public Result removeBookFromList(@PathVariable Long id, @RequestParam Long bookId) throws Exception {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        bookListService.removeBookFromList(id, bookId, userId);
        return Result.success();
    }

    /**
     * 删除书单
     * DELETE /api/book-lists/{id}
     */
    @DeleteMapping("/{id}")
    public Result deleteBookList(@PathVariable Long id) throws Exception {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        bookListService.deleteBookList(id, userId);
        return Result.success();
    }
}

