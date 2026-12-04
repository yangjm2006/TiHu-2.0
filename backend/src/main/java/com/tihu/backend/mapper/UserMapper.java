package com.tihu.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tihu.backend.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 用户Mapper
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {
    /**
     * 按用户名查询用户
     */
    @Select("SELECT * FROM `user` WHERE username = #{username} AND is_deleted = 0")
    User selectByUsername(String username);

    @Select("SELECT * FROM `user` WHERE username = #{username} AND is_deleted = 0 FOR UPDATE")
    User lockByUsername(String username);

    @Select("SELECT * FROM `user` WHERE id = #{id} AND is_deleted = 0 FOR UPDATE")
    User lockById(Long id);

    @Update("UPDATE `user` SET status = #{status}, ban_expire_time = #{expiry} WHERE id = #{id} AND is_deleted = 0")
    void updateBan(Long id, int status, LocalDateTime expiry);

    @Update("UPDATE `user` SET password = #{hash} WHERE id = #{id} AND is_deleted = 0")
    void updatePasswordHash(Long id, String hash);
}
