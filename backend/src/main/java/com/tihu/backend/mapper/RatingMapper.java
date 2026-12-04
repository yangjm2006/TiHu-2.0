package com.tihu.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tihu.backend.entity.Rating;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface RatingMapper extends BaseMapper<Rating> {
    record ScoreBucket(Long bookId, int score, long votes, Integer myScore) {}

    @Select("""
            <script>
            SELECT book_id AS bookId, score, COUNT(*) AS votes,
                   MAX(CASE WHEN user_id = #{viewerId,jdbcType=BIGINT} THEN score END) AS myScore
            FROM rating WHERE book_id IN
              <foreach collection="bookIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            GROUP BY book_id, score
            </script>
            """)
    List<ScoreBucket> getRatingDistribution(@Param("bookIds") List<Long> bookIds, @Param("viewerId") Long viewerId);
}

