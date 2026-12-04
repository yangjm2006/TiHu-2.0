package com.tihu.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tihu.backend.entity.Collection;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface CollectionMapper extends BaseMapper<Collection> {
    @Insert("""
            INSERT INTO collection (user_id, book_id, status)
            VALUES (#{userId}, #{bookId}, COALESCE(#{status,jdbcType=VARCHAR}, 'WANT'))
            ON DUPLICATE KEY UPDATE status = COALESCE(#{status,jdbcType=VARCHAR}, status)
            """)
    void saveReadingStatus(@Param("userId") long userId, @Param("bookId") long bookId,
                           @Param("status") String status);
}

