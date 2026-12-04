package com.tihu.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tihu.backend.entity.Book;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface BookMapper extends BaseMapper<Book> {
    @Select("SELECT id FROM book WHERE id = #{id} AND is_deleted = 0 FOR UPDATE")
    Long lockActiveBook(Long id);

    @Select("SELECT id FROM book WHERE id = #{id} AND is_deleted = 0 FOR SHARE")
    Long shareActiveBook(Long id);

    @Update("""
            UPDATE book b SET avg_rating = (SELECT COALESCE(AVG(score), 0) FROM rating WHERE book_id = b.id),
                              rating_count = (SELECT COUNT(*) FROM rating WHERE book_id = b.id)
            WHERE b.id = #{bookId} AND b.is_deleted = 0
            """)
    void refreshRatingStats(Long bookId);
}

