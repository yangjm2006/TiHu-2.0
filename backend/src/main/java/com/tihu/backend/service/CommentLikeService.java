package com.tihu.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.tihu.backend.entity.CommentLike;

/**
 * 评论点赞/点踩Service
 */
public interface CommentLikeService extends IService<CommentLike> {
    void likeComment(Long userId, Long commentId);

    void dislikeComment(Long userId, Long commentId);

    void cancelLike(Long userId, Long commentId);

    void toggleVote(Long userId, Long commentId, int target);
}

