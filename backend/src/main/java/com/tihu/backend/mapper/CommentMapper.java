package com.tihu.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tihu.backend.entity.Comment;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface CommentMapper extends BaseMapper<Comment> {
    @Select("SELECT id FROM `comment` WHERE id = #{id} AND is_deleted = 0 FOR UPDATE")
    Long lockActiveComment(Long id);

    @Update("""
            UPDATE `comment`
            SET like_count = (
                SELECT COUNT(*) FROM comment_like WHERE comment_id = #{id} AND like_type = 0
            ), dislike_count = (
                SELECT COUNT(*) FROM comment_like WHERE comment_id = #{id} AND like_type = 1
            )
            WHERE id = #{id}
            """)
    void refreshVoteCounts(Long id);
}

