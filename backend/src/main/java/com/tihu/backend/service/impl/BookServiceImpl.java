package com.tihu.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.dto.BookPreview;
import com.tihu.backend.entity.Book;
import com.tihu.backend.entity.BookTag;
import com.tihu.backend.entity.Collection;
import com.tihu.backend.entity.Tag;
import com.tihu.backend.mapper.BookMapper;
import com.tihu.backend.mapper.BookTagMapper;
import com.tihu.backend.mapper.CollectionMapper;
import com.tihu.backend.repository.BookRepository;
import com.tihu.backend.repository.TagRepository;
import com.tihu.backend.service.BookService;
import com.tihu.backend.service.RatingService;
import com.tihu.backend.service.TagService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class BookServiceImpl extends ServiceImpl<BookMapper, Book> implements BookService {

    private static final int SHOWCASE_SIZE = 3;

    @Autowired
    private RatingService ratingService;

    @Autowired
    private TagService tagService;

    @Autowired
    private BookTagMapper bookTagMapper;

    @Autowired
    private CollectionMapper collectionMapper;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private TagRepository tagRepository;

    @Override
    @Transactional(readOnly = true)
    public List<BookPreview> getShowcase() {
        return bookRepository.findShowcase(PageRequest.of(0, SHOWCASE_SIZE));
    }

    @Override
    public Page<Book> getBooks(int pageNum, int pageSize, String sort) {
        return searchBooks(null, null, pageNum, pageSize, sort);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Book> searchBooks(String keyword, List<String> tags, int pageNum, int pageSize, String sort) {
        int page = Math.max(1, pageNum);
        int size = pageSize <= 0 ? 10 : Math.min(pageSize, 1000);
        if ((long) (page - 1) * size > Integer.MAX_VALUE) {
            throw new ApiException(400, "页码过大");
        }
        var pageable = PageRequest.of(page - 1, size, bookSort(sort));
        List<String> normalizedTags = normalizeTags(tags);
        String pattern = "%" + (keyword == null ? "" : keyword.trim()) + "%";

        var result = normalizedTags.isEmpty()
                ? bookRepository.search(pattern, pageable)
                : bookRepository.searchWithAllTags(pattern, normalizedTags, normalizedTags.size(), pageable);
        attachTags(result.getContent());

        Page<Book> response = new Page<>(page, size, result.getTotalElements());
        response.setRecords(result.getContent());
        return response;
    }

    @Override
    public Page<Book> searchByTitle(String keyword, int pageNum, int pageSize, String sort) {
        return searchBooks(keyword, null, pageNum, pageSize, sort);
    }

    @Override
    public Page<Book> searchByTags(List<String> tags, int pageNum, int pageSize, String sort) {
        return searchBooks(null, tags, pageNum, pageSize, sort);
    }

    @Override
    public List<Tag> getBookTags(Long bookId) {
        Book book = this.getById(bookId);
        if (book == null || book.getIsDeleted() == 1) {
            throw new ApiException(404, "图书不存在");
        }

        List<BookTag> relations = bookTagMapper.selectList(
                new LambdaQueryWrapper<BookTag>().eq(BookTag::getBookId, bookId)
        );
        if (relations.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> tagIds = relations.stream().map(BookTag::getTagId).toList();
        return tagService.listByIds(tagIds);
    }

    @Override
    public List<String> getBookTagNames(Long bookId) {
        return getBookTags(bookId).stream().map(Tag::getName).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void replaceBookTags(Long bookId, List<String> tagNames) {
        Book book = this.getById(bookId);
        if (book == null || book.getIsDeleted() == 1) {
            throw new ApiException(404, "图书不存在");
        }

        bookTagMapper.delete(new LambdaQueryWrapper<BookTag>().eq(BookTag::getBookId, bookId));

        List<String> normalizedTags = normalizeTags(tagNames);
        if (normalizedTags.isEmpty()) {
            return;
        }

        for (String tagName : normalizedTags) {
            Tag tag = tagService.lambdaQuery().eq(Tag::getName, tagName).one();
            if (tag == null) {
                tag = new Tag();
                tag.setName(tagName);
                tagService.save(tag);
            }

            BookTag relation = new BookTag();
            relation.setBookId(bookId);
            relation.setTagId(tag.getId());
            bookTagMapper.insert(relation);
        }
    }

    @Override
    public Object getBookDetail(Long bookId) {
        Book book = bookRepository.findByIdAndIsDeleted(bookId, 0).orElse(null);
        if (book == null) {
            return null;
        }
        attachTags(Collections.singletonList(book));

        Object ratingStats = ratingService.getRatingStats(bookId);
        Long favoriteCount = collectionMapper.selectCount(
                new LambdaQueryWrapper<Collection>().eq(Collection::getBookId, bookId)
        );

        Map<String, Object> detail = new HashMap<>();
        detail.put("bookInfo", book);
        detail.put("ratings", ratingStats);
        detail.put("tags", book.getTags());
        detail.put("favoriteCount", favoriteCount);
        detail.put("favoritesCount", favoriteCount);
        detail.put("collectCount", favoriteCount);
        detail.put("collectionCount", favoriteCount);
        detail.put("collectedCount", favoriteCount);
        return detail;
    }

    @Override
    public List<Book> getBooksWithTags(List<Long> bookIds) {
        if (bookIds.isEmpty()) {
            return List.of();
        }
        List<Book> books = this.listByIds(bookIds);
        attachTags(books);
        return books;
    }

    private void attachTags(List<Book> books) {
        if (books.isEmpty()) {
            return;
        }
        List<Long> bookIds = books.stream().map(Book::getId).toList();
        Map<Long, List<String>> tagsByBook = new HashMap<>();
        for (TagRepository.BookTagName tag : tagRepository.findBookTagNames(bookIds)) {
            tagsByBook.computeIfAbsent(tag.getBookId(), key -> new ArrayList<>()).add(tag.getName());
        }
        for (Book book : books) {
            book.setTags(tagsByBook.getOrDefault(book.getId(), List.of()));
        }
    }

    private List<String> normalizeTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> normalized = new LinkedHashSet<>();
        for (String tag : tags) {
            if (tag == null) {
                continue;
            }
            String[] parts = tag.split("[,，]");
            for (String part : parts) {
                String value = part.trim();
                if (!value.isEmpty()) {
                    normalized.add(value);
                }
            }
        }
        return new ArrayList<>(normalized);
    }

    private Sort bookSort(String sort) {
        String mode = sort == null ? "" : sort.trim().toLowerCase(Locale.ROOT);
        return switch (mode) {
            case "rating_desc" -> Sort.by(Sort.Order.desc("avgRating"), Sort.Order.asc("title"), Sort.Order.asc("id"));
            case "title_asc" -> Sort.by("title", "id");
            default -> Sort.by("createTime", "id");
        };
    }
}
