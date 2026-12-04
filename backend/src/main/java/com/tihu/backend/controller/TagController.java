package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.common.Result;
import com.tihu.backend.entity.Tag;
import com.tihu.backend.repository.TagRepository;
import com.tihu.backend.service.TagService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 标签接口
 */
@RestController
@RequestMapping("/api/tags")
public class TagController {

    @Autowired
    private TagService tagService;

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    private JdbcClient jdbc;

    /**
     * 获取标签列表
     * GET /api/tags
     */
    @GetMapping
    public Result getTags(@RequestParam(defaultValue = "false") boolean withCounts) {
        if (withCounts) {
            List<TagCount> tags = jdbc.sql("""
                    SELECT t.name, COUNT(b.id) AS book_count
                    FROM tag t
                    LEFT JOIN book_tag bt ON bt.tag_id = t.id
                    LEFT JOIN book b ON b.id = bt.book_id AND b.is_deleted = 0
                    GROUP BY t.id, t.name
                    ORDER BY t.name
                    """).query((row, index) -> new TagCount(row.getString("name"), row.getLong("book_count")))
                    .list();
            return Result.success(tags);
        }
        List<Tag> tags = tagRepository.findAllByOrderByNameAsc();
        return Result.success(tags);
    }

    /**
     * 创建标签（管理员）
     * POST /api/tags
     */
    @PostMapping
    public Result createTag(@RequestBody Tag tag) {
        StpUtil.checkRole("ADMIN");
        normalizeTag(tag);
        if (tagService.lambdaQuery().eq(Tag::getName, tag.getName()).count() > 0) {
            throw new ApiException(409, "标签已存在");
        }
        tagService.save(tag);
        return Result.success(tag);
    }

    private record TagCount(String name, long bookCount) {}

    private void normalizeTag(Tag tag) {
        if (tag == null || tag.getName() == null || tag.getName().trim().isEmpty()) {
            throw new ApiException(400, "标签名不能为空");
        }
        tag.setName(tag.getName().trim());
        if (tag.getDescription() != null) {
            tag.setDescription(tag.getDescription().trim());
        }
    }
}

