package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.common.PageData;
import com.tihu.backend.common.Result;
import com.tihu.backend.service.MessageService;
import com.tihu.backend.service.MessageUpdates;
import com.tihu.backend.service.UserService;
import com.tihu.backend.entity.User;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 私信相关接口
 */
@RestController
@RequestMapping("/api/messages")
public class MessageController {

    @Autowired
    private MessageService messageService;

    @Autowired
    private UserService userService;

    @Autowired
    private MessageUpdates messageUpdates;

    @GetMapping(value = "/updates", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter updates(HttpServletResponse response) {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Accel-Buffering", "no");
        return messageUpdates.subscribe(userId);
    }

    /**
     * 发送私信
     * POST /api/messages?receiverId=xxx&content=xxx 或 /api/messages?receiverUsername=xxx&content=xxx
     */
    @PostMapping
    public Result sendMessage(@RequestParam(required = false) Long receiverId,
                              @RequestParam(required = false) String receiverUsername,
                              @RequestParam String content) throws Exception {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        Long peerId = resolvePeerId(receiverId, receiverUsername);
        Object message = messageService.sendMessage(userId, peerId, content);
        messageUpdates.changed(userId);
        messageUpdates.changed(peerId);
        return Result.success(message);
    }

    /**
     * 获取与某用户的对话历史
     * GET /api/messages/conversation/{peerIdOrUsername}?page=1&size=100
     */
    @GetMapping("/conversation/{peer}")
    public Result getConversation(@PathVariable String peer,
                                  @RequestParam(defaultValue = "1") int page,
                                  @RequestParam(defaultValue = "100") int size,
                                  @RequestParam(defaultValue = "false") boolean newestFirst) {
        Long currentUserId = Long.parseLong(StpUtil.getLoginId().toString());
        Page<Object> messages = messageService.getConversation(currentUserId, resolvePeerId(peer), page, size, newestFirst);
        return Result.success(PageData.of(messages));
    }

    /**
     * 获取对话列表
     * GET /api/messages/conversations
     */
    @GetMapping("/conversations")
    public Result getConversationList() {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        Object list = messageService.getConversationList(userId);
        return Result.success(list);
    }

    /**
     * 未读私信数
     * GET /api/messages/unread-count
     */
    @GetMapping("/unread-count")
    public Result getUnreadCount() {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        return Result.success(java.util.Map.of("count", messageService.countUnread(userId)));
    }

    /**
     * 把与某用户的对话标为已读
     * PUT /api/messages/conversation/{peerIdOrUsername}/read
     */
    @PutMapping("/conversation/{peer}/read")
    public Result markConversationRead(@PathVariable String peer, @RequestParam(required = false) Long through) {
        Long userId = Long.parseLong(StpUtil.getLoginId().toString());
        int updated = messageService.markConversationRead(userId, resolvePeerId(peer), through);
        if (updated > 0) {
            messageUpdates.changed(userId);
        }
        return Result.success(java.util.Map.of("updated", updated));
    }

    private Long resolvePeerId(Long peerId, String username) {
        if (peerId != null) {
            return peerId;
        }
        if (username == null || username.isBlank()) {
            throw new ApiException(400, "receiverId或receiverUsername不能为空");
        }
        return lookupUsername(username.trim());
    }

    private Long resolvePeerId(String identifier) {
        if (identifier.matches("\\d+")) {
            try {
                return Long.parseLong(identifier);
            } catch (NumberFormatException e) {
                throw new ApiException(400, "用户编号无效");
            }
        }
        return lookupUsername(identifier);
    }

    private Long lookupUsername(String identifier) {
        User user = userService.getUserByUsername(identifier);
        if (user == null) {
            throw new ApiException(404, "用户不存在");
        }
        return user.getId();
    }
}

