package com.tihu.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.entity.Book;
import com.tihu.backend.entity.BookList;
import com.tihu.backend.entity.BookListItem;
import com.tihu.backend.entity.User;
import com.tihu.backend.mapper.BookListItemMapper;
import com.tihu.backend.mapper.BookListMapper;
import com.tihu.backend.mapper.BookListItemMapper.ListedBook;
import com.tihu.backend.mapper.BookMapper;
import com.tihu.backend.mapper.UserMapper;
import com.tihu.backend.service.BookListService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class BookListServiceImpl extends ServiceImpl<BookListMapper, BookList> implements BookListService {

    @Autowired
    private BookListItemMapper bookListItemMapper;

    @Autowired
    private BookMapper bookMapper;

    @Autowired
    private UserMapper userMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Object createBookList(Long userId, String title, String description, Boolean publicVisible, String visibility, Long initialBookId) throws Exception {
        String normalizedTitle = validateTitle(title);
        String normalizedDescription = validateDescription(description);
        BookList bookList = new BookList();
        bookList.setUserId(userId);
        bookList.setTitle(normalizedTitle);
        bookList.setDescription(description == null ? null : normalizedDescription);
        bookList.setIsPublic(resolvePublicVisible(publicVisible, visibility));
        this.save(bookList);
        if (initialBookId != null) {
            addBookToList(bookList.getId(), initialBookId, userId);
        }

        Map<String, Object> data = new HashMap<>();
        Object record = toBookListRecords(List.of(bookList)).getFirst();
        data.put("bookList", record);
        data.put("list", record);
        return data;
    }

    @Override
    public Page<Object> getUserBookLists(Long userId, int pageNum, int pageSize) {
        Page<BookList> page = this.page(new Page<>(pageNum, pageSize),
            new LambdaQueryWrapper<BookList>().eq(BookList::getUserId, userId)
                    .orderByDesc(BookList::getCreateTime).orderByDesc(BookList::getId));

        return toBookListPage(page);
    }

    @Override
    public Page<Object> getVisibleBookLists(Long viewerUserId, int pageNum, int pageSize) {
        LambdaQueryWrapper<BookList> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(q -> q.eq(BookList::getUserId, viewerUserId)
                .or()
                .eq(BookList::getIsPublic, true)
                .or()
                .isNull(BookList::getIsPublic))
            .orderByDesc(BookList::getCreateTime, BookList::getId);

        Page<BookList> page = this.page(new Page<>(pageNum, pageSize), wrapper);
        return toBookListPage(page);
    }

    @Override
    public Object getPublicBookList(Long id) {
        BookList bookList = this.getById(id);
        if (bookList == null || !isPublic(bookList)) {
            throw new ApiException(404, "书单不存在");
        }
        return toBookListRecords(List.of(bookList)).getFirst();
    }

    @Override
    public Page<Object> getPublicBookLists(int pageNum, int pageSize) {
        var wrapper = new LambdaQueryWrapper<BookList>()
                .and(query -> query.eq(BookList::getIsPublic, true).or().isNull(BookList::getIsPublic))
                .orderByDesc(BookList::getCreateTime)
                .orderByDesc(BookList::getId);
        return toBookListPage(this.page(new Page<>(pageNum, pageSize), wrapper));
    }

    @Override
    @Transactional
    public void updateDetails(Long bookListId, Long userId, String title, String description) {
        String normalizedTitle = validateTitle(title);
        String normalizedDescription = validateDescription(description);
        boolean updated = this.update(new LambdaUpdateWrapper<BookList>()
                .eq(BookList::getId, bookListId)
                .eq(BookList::getUserId, userId)
                .set(BookList::getTitle, normalizedTitle)
                .set(BookList::getDescription, normalizedDescription));
        if (!updated) {
            lockOwnedBookList(bookListId, userId, "无权修改他人书单");
        }
    }

    private String validateTitle(String title) {
        String value = title == null ? "" : title.trim();
        if (value.isEmpty() || value.length() > 100) {
            throw new ApiException(400, "书单标题须为 1–100 个字符");
        }
        return value;
    }

    private String validateDescription(String description) {
        if (description != null && description.length() > 2000) {
            throw new ApiException(400, "书单简介最多 2000 个字符");
        }
        return description == null ? "" : description.trim();
    }

    @Override
    public Object getBookListDetail(Long bookListId, Long currentUserId) {
        BookList bookList = this.getById(bookListId);
        if (bookList == null) {
            throw new ApiException(404, "书单不存在");
        }
        if (!bookList.getUserId().equals(currentUserId) && !isPublic(bookList)) {
            throw new ApiException(403, "无权查看私密书单");
        }
        return toBookListRecords(List.of(bookList)).getFirst();
    }

    @Override
    @Transactional
    public void updateVisibility(Long bookListId, Long userId, Boolean publicVisible, String visibility) throws Exception {
        if (publicVisible == null && !StringUtils.hasText(visibility)) {
            throw new ApiException(400, "请选择书单可见性");
        }
        lockOwnedBookList(bookListId, userId, "无权修改他人书单");
        this.update(new LambdaUpdateWrapper<BookList>()
                .eq(BookList::getId, bookListId)
                .set(BookList::getIsPublic, resolvePublicVisible(publicVisible, visibility)));
    }

    @Override
    @Transactional
    public void addBookToList(Long bookListId, Long bookId, Long userId) throws Exception {
        lockOwnedBookList(bookListId, userId, "无权修改他人书单");
        if (bookMapper.shareActiveBook(bookId) == null) {
            throw new ApiException(404, "图书不存在");
        }
        appendBook(bookListId, bookId);
    }

    private void appendBook(Long bookListId, Long bookId) {
        LambdaQueryWrapper<BookListItem> existingWrapper = new LambdaQueryWrapper<>();
        existingWrapper.eq(BookListItem::getBookListId, bookListId).eq(BookListItem::getBookId, bookId);
        if (bookListItemMapper.selectCount(existingWrapper) > 0) {
            return;
        }

        // 追加到末尾。按现有最大位置 + 1 计算，移除过图书后也不会与已有位置重复。
        BookListItem last = bookListItemMapper.selectOne(new LambdaQueryWrapper<BookListItem>()
                .eq(BookListItem::getBookListId, bookListId)
                .orderByDesc(BookListItem::getSortOrder)
                .orderByDesc(BookListItem::getId)
                .last("LIMIT 1"));
        int nextPosition = last == null || last.getSortOrder() == null ? 0 : last.getSortOrder() + 1;
        BookListItem item = new BookListItem();
        item.setBookListId(bookListId);
        item.setBookId(bookId);
        item.setSortOrder(nextPosition);
        bookListItemMapper.insert(item);
    }

    @Override
    @Transactional
    public void addBookToListByTitle(Long bookListId, String bookTitle, Long userId) throws Exception {
        if (!StringUtils.hasText(bookTitle)) {
            throw new ApiException(400, "图书名称不能为空");
        }
        lockOwnedBookList(bookListId, userId, "无权修改他人书单");
        Book book = bookMapper.selectOne(new LambdaQueryWrapper<Book>()
                .select(Book::getId)
                .eq(Book::getTitle, bookTitle.trim())
                .last("LIMIT 1 FOR SHARE"));
        if (book == null) {
            throw new ApiException(404, "书名不存在");
        }
        appendBook(bookListId, book.getId());
    }

    @Override
    @Transactional
    public void removeBookFromList(Long bookListId, Long bookId, Long userId) throws Exception {
        lockOwnedBookList(bookListId, userId, "无权修改他人书单");
        bookListItemMapper.delete(new LambdaQueryWrapper<BookListItem>()
            .eq(BookListItem::getBookListId, bookListId)
            .eq(BookListItem::getBookId, bookId));
    }

    @Override
    @Transactional
    public void reorderBooks(Long bookListId, List<Long> bookIds, Long userId) {
        lockOwnedBookList(bookListId, userId, "无权修改他人书单");
        if (bookIds == null || bookIds.isEmpty()) {
            throw new ApiException(400, "请提供新的图书顺序");
        }
        if (new HashSet<>(bookIds).size() != bookIds.size()) {
            throw new ApiException(400, "图书顺序中有重复的图书");
        }
        List<BookListItem> items = bookListItemMapper.selectList(new LambdaQueryWrapper<BookListItem>()
                .eq(BookListItem::getBookListId, bookListId)
                .orderByAsc(BookListItem::getSortOrder)
                .orderByAsc(BookListItem::getId));
        Map<Long, BookListItem> byBook = new LinkedHashMap<>();
        items.forEach(item -> byBook.put(item.getBookId(), item));
        if (!byBook.keySet().containsAll(bookIds)) {
            throw new ApiException(400, "只能调整书单内已有图书的顺序");
        }

        // 页面只展示上架图书；未提交的条目（如已下架图书）保持原有相对顺序，排在最后。
        List<BookListItem> ordered = new ArrayList<>();
        bookIds.forEach(id -> ordered.add(byBook.remove(id)));
        ordered.addAll(byBook.values());
        for (int position = 0; position < ordered.size(); position++) {
            BookListItem item = ordered.get(position);
            if (!Integer.valueOf(position).equals(item.getSortOrder())) {
                bookListItemMapper.update(null, new LambdaUpdateWrapper<BookListItem>()
                        .eq(BookListItem::getId, item.getId())
                        .set(BookListItem::getSortOrder, position));
            }
        }
    }

    @Override
    @Transactional
    public void deleteBookList(Long bookListId, Long userId) throws Exception {
        lockOwnedBookList(bookListId, userId, "无权删除他人书单");
        bookListItemMapper.delete(new LambdaQueryWrapper<BookListItem>().eq(BookListItem::getBookListId, bookListId));
        boolean removed = this.removeById(bookListId);
        if (!removed) {
            throw new ApiException(404, "书单不存在");
        }
    }

    @Override
    public Object getProfileBookLists(Long profileUserId, Long viewerUserId) {
        LambdaQueryWrapper<BookList> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(BookList::getUserId, profileUserId);
        if (!profileUserId.equals(viewerUserId)) {
            wrapper.and(q -> q.eq(BookList::getIsPublic, true).or().isNull(BookList::getIsPublic));
        }
        wrapper.orderByDesc(BookList::getCreateTime, BookList::getId);

        return toBookListRecords(this.list(wrapper));
    }

    private void lockOwnedBookList(Long bookListId, Long userId, String message) {
        BookList bookList = this.getOne(new LambdaQueryWrapper<BookList>()
                .select(BookList::getUserId).eq(BookList::getId, bookListId).last("FOR UPDATE"));
        if (bookList == null) {
            throw new ApiException(404, "书单不存在");
        }
        if (!bookList.getUserId().equals(userId)) {
            throw new ApiException(403, message);
        }
    }

    private Boolean resolvePublicVisible(Boolean publicVisible, String visibility) {
        if (publicVisible != null) {
            return publicVisible;
        }
        if (StringUtils.hasText(visibility)) {
            return switch (visibility.trim().toUpperCase(Locale.ROOT)) {
                case "PRIVATE", "私密" -> false;
                case "PUBLIC", "公开" -> true;
                default -> throw new ApiException(400, "书单可见性必须为公开或私密");
            };
        }
        return true;
    }

    private boolean isPublic(BookList bookList) {
        return bookList.getIsPublic() == null || Boolean.TRUE.equals(bookList.getIsPublic());
    }

    private Page<Object> toBookListPage(Page<BookList> source) {
        Page<Object> result = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        result.setPages(source.getPages());
        result.setRecords(toBookListRecords(source.getRecords()));
        return result;
    }

    private List<Object> toBookListRecords(List<BookList> lists) {
        if (lists.isEmpty()) {
            return List.of();
        }
        var ownerIds = lists.stream().map(BookList::getUserId).distinct().toList();
        var owners = userMapper.selectList(new LambdaQueryWrapper<User>()
                        .select(User::getId, User::getUsername).in(User::getId, ownerIds))
                .stream().collect(Collectors.toMap(User::getId, User::getUsername));
        var listIds = lists.stream().map(BookList::getId).toList();
        var books = bookListItemMapper.findVisibleBooks(listIds).stream()
                .collect(Collectors.groupingBy(ListedBook::listId));
        return lists.stream().<Object>map(list -> toBookListRecord(list, owners.get(list.getUserId()),
                books.getOrDefault(list.getId(), List.of()))).toList();
    }

    private Map<String, Object> toBookListRecord(BookList bookList, String owner, List<ListedBook> visibleBooks) {
        List<Long> bookIds = visibleBooks.stream().map(ListedBook::bookId).toList();
        List<Map<String, Object>> bookInfos = visibleBooks.stream()
            .map(book -> {
                Map<String, Object> data = new HashMap<>();
                data.put("id", book.bookId());
                data.put("bookId", book.bookId());
                data.put("title", book.title());
                data.put("bookTitle", book.title());
                data.put("author", book.author());
                data.put("bookAuthor", book.author());
                data.put("description", book.description());
                return data;
            })
            .toList();
        boolean publicVisible = isPublic(bookList);

        Map<String, Object> record = new HashMap<>();
        record.put("id", bookList.getId());
        record.put("listId", bookList.getId());
        record.put("owner", owner);
        record.put("username", owner);
        record.put("user", owner);
        record.put("userId", bookList.getUserId());
        record.put("title", bookList.getTitle());
        record.put("description", bookList.getDescription());
        record.put("intro", bookList.getDescription());
        record.put("bookIds", bookIds);
        record.put("bookIdList", bookIds);
        record.put("books", bookIds);
        record.put("bookInfos", bookInfos);
        record.put("bookCount", bookIds.size());
        record.put("count", bookIds.size());
        record.put("publicVisible", publicVisible);
        record.put("isPublic", publicVisible);
        record.put("public", publicVisible);
        record.put("visible", publicVisible);
        record.put("visibility", publicVisible ? "PUBLIC" : "PRIVATE");
        record.put("privacy", publicVisible ? "PUBLIC" : "PRIVATE");
        record.put("mode", publicVisible ? "PUBLIC" : "PRIVATE");
        record.put("createTime", bookList.getCreateTime());
        record.put("updatedAt", bookList.getUpdateTime());
        return record;
    }
}

