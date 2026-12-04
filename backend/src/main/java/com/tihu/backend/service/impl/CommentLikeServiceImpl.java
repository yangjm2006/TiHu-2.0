package com.tihu.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.entity.CommentLike;
import com.tihu.backend.mapper.CommentLikeMapper;
import com.tihu.backend.mapper.CommentMapper;
import com.tihu.backend.service.CommentLikeService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommentLikeServiceImpl extends ServiceImpl<CommentLikeMapper, CommentLike> implements CommentLikeService {
    private static final int LIKE = 0;
    private static final int DISLIKE = 1;

    private final CommentMapper commentMapper;

    public CommentLikeServiceImpl(CommentMapper commentMapper) {
        this.commentMapper = commentMapper;
    }

    @Override
    @Transactional
    public void likeComment(Long userId, Long commentId) {
        changeVote(userId, commentId, LIKE, false);
    }

    @Override
    @Transactional
    public void dislikeComment(Long userId, Long commentId) {
        changeVote(userId, commentId, DISLIKE, false);
    }

    @Override
    @Transactional
    public void cancelLike(Long userId, Long commentId) {
        changeVote(userId, commentId, null, false);
    }

    @Override
    @Transactional
    public void toggleVote(Long userId, Long commentId, int target) {
        Integer type = switch (target) {
            case 1 -> LIKE;
            case -1 -> DISLIKE;
            case 0 -> null;
            default -> throw new ApiException(400, "target必须为1、-1或0");
        };
        changeVote(userId, commentId, type, true);
    }

    private void changeVote(Long userId, Long commentId, Integer requestedType, boolean toggle) {
        var byUserAndComment = new LambdaQueryWrapper<CommentLike>()
                .eq(CommentLike::getUserId, userId)
                .eq(CommentLike::getCommentId, commentId);

        // Serialize vote writes and count updates for the same comment across requests.
        if (commentMapper.lockActiveComment(commentId) == null) {
            if (requestedType != null) {
                throw new ApiException(404, "评论不存在");
            }
            remove(byUserAndComment);
            return;
        }

        CommentLike existing = getOne(byUserAndComment);
        if (existing == null) {
            if (requestedType == null) {
                return;
            }
            CommentLike vote = new CommentLike();
            vote.setUserId(userId);
            vote.setCommentId(commentId);
            vote.setLikeType(requestedType);
            save(vote);
        } else {
            boolean sameVote = existing.getLikeType().equals(requestedType);
            if (requestedType == null || (sameVote && toggle)) {
                removeById(existing.getId());
            } else if (sameVote) {
                return;
            } else {
                existing.setLikeType(requestedType);
                updateById(existing);
            }
        }
        commentMapper.refreshVoteCounts(commentId);
    }
}
