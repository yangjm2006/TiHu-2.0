package com.tihu.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tihu.backend.entity.Message;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MessageMapper extends BaseMapper<Message> {
    @Select("""
            WITH participants AS (
                SELECT id, create_time, receiver_id AS peer_id
                FROM message WHERE sender_id = #{userId}
                UNION ALL
                SELECT id, create_time, sender_id AS peer_id
                FROM message WHERE receiver_id = #{userId} AND sender_id <> #{userId}
            ), ranked AS (
                SELECT id, ROW_NUMBER() OVER (
                    PARTITION BY peer_id ORDER BY create_time DESC, id DESC
                ) AS position_in_conversation
                FROM participants
            )
            SELECT m.*
            FROM ranked r JOIN message m ON m.id = r.id
            WHERE r.position_in_conversation = 1
            ORDER BY m.create_time DESC, m.id DESC
            """)
    List<Message> selectLatestForUser(Long userId);

    @Select("""
            SELECT sender_id AS peerId, COUNT(*) AS unread
            FROM message
            WHERE receiver_id = #{userId} AND read_at IS NULL
            GROUP BY sender_id
            """)
    List<UnreadCount> countUnreadBySender(Long userId);

    @lombok.Data
    class UnreadCount {
        private Long peerId;
        private Long unread;
    }
}

