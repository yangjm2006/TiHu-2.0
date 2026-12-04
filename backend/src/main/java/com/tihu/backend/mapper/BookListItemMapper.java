package com.tihu.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tihu.backend.entity.BookListItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface BookListItemMapper extends BaseMapper<BookListItem> {
    record ListedBook(Long listId, Long bookId, String title, String author, String description) {}

    @Select("""
            <script>
            SELECT i.book_list_id AS listId, b.id AS bookId, b.title, b.author, b.description
            FROM book_list_item i JOIN book b ON b.id = i.book_id AND b.is_deleted = 0
            WHERE i.book_list_id IN
              <foreach collection="listIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            ORDER BY i.book_list_id, i.sort_order, i.id
            </script>
            """)
    List<ListedBook> findVisibleBooks(@Param("listIds") List<Long> listIds);
}

