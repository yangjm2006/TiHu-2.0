package com.tihu.backend.dto;

import com.tihu.backend.entity.User;

import java.time.LocalDateTime;

/** Ordinary readers may see these profile fields when looking up another account. */
public record UserDTO(Long id, String username, String role, String avatar, String bio, LocalDateTime createTime) {
    public static UserDTO from(User user) {
        return new UserDTO(user.getId(), user.getUsername(), user.getRole(), user.getAvatar(), user.getBio(), user.getCreateTime());
    }

    public String getAvatarUrl() {
        return avatar;
    }
}
