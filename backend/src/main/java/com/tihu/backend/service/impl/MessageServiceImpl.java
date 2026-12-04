package com.tihu.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.entity.Message;
import com.tihu.backend.entity.User;
import com.tihu.backend.mapper.MessageMapper;
import com.tihu.backend.mapper.UserMapper;
import com.tihu.backend.service.MessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MessageServiceImpl extends ServiceImpl<MessageMapper, Message> implements MessageService {

    @Autowired
    private UserMapper userMapper;

    @Override
    public Object sendMessage(Long senderId, Long receiverId, String content) throws Exception {
        if (senderId.equals(receiverId)) {
            throw new ApiException(400, "不能给自己发送私信");
        }
        if (!StringUtils.hasText(content)) {
            throw new ApiException(400, "消息内容不能为空");
        }
        String text = content.trim();
        if (text.getBytes(StandardCharsets.UTF_8).length > 65_535) {
            throw new ApiException(400, "消息内容过长");
        }
        User receiver = userMapper.selectById(receiverId);
        if (receiver == null) {
            throw new ApiException(404, "用户不存在");
        }
        Message message = new Message();
        message.setSenderId(senderId);
        message.setReceiverId(receiverId);
        message.setContent(text);
        this.save(message);
        return toMessageRecord(message, userMapper.selectById(senderId), receiver);
    }

    @Override
    public Page<Object> getConversation(Long userId, Long otherUserId, int pageNum, int pageSize, boolean newestFirst) {
        User peer = userMapper.selectById(otherUserId);
        if (peer == null) {
            throw new ApiException(404, "用户不存在");
        }
        LambdaQueryWrapper<Message> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(q -> q.eq(Message::getSenderId, userId).eq(Message::getReceiverId, otherUserId)
            .or().eq(Message::getSenderId, otherUserId).eq(Message::getReceiverId, userId))
            .orderBy(true, !newestFirst, Message::getCreateTime, Message::getId);
        
        Page<Message> page = this.page(new Page<>(Math.max(1, pageNum), Math.clamp(pageSize, 1, 1000)), wrapper);
        Page<Object> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        User viewer = newestFirst ? null : userMapper.selectById(userId);
        result.setRecords(page.getRecords().stream().<Object>map(message -> {
            if (newestFirst) {
                return new ChatMessage(message.getId().toString(), message.getSenderId().toString(),
                        message.getContent(), message.getCreateTime());
            }
            boolean sent = userId.equals(message.getSenderId());
            return toMessageRecord(message, sent ? viewer : peer, sent ? peer : viewer);
        }).toList());
        return result;
    }

    @Override
    public Object getConversationList(Long userId) {
        List<Message> latest = baseMapper.selectLatestForUser(userId);
        var ids = latest.stream().map(message -> peerId(message, userId)).toList();
        Map<Long, User> peers = ids.isEmpty() ? Map.of() : userMapper.selectByIds(ids).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Long> unread = baseMapper.countUnreadBySender(userId).stream()
                .collect(Collectors.toMap(MessageMapper.UnreadCount::getPeerId, MessageMapper.UnreadCount::getUnread));
        List<Object> records = latest.stream().<Object>map(message -> {
            Long id = peerId(message, userId);
            Map<String, Object> record = toConversationRecord(id, peers.get(id), message);
            record.put("unreadCount", unread.getOrDefault(id, 0L));
            return record;
        }).toList();
        Page<Object> page = new Page<>(1, Math.max(records.size(), 1), records.size());
        page.setRecords(records);
        page.setPages(1);
        return com.tihu.backend.common.PageData.of(page);
    }

    @Override
    public long countUnread(Long userId) {
        return this.count(new LambdaQueryWrapper<Message>()
                .eq(Message::getReceiverId, userId)
                .isNull(Message::getReadAt));
    }

    @Override
    public int markConversationRead(Long userId, Long otherUserId, Long through) {
        return baseMapper.update(null, new LambdaUpdateWrapper<Message>()
                .eq(Message::getReceiverId, userId)
                .eq(Message::getSenderId, otherUserId)
                .le(through != null, Message::getId, through)
                .isNull(Message::getReadAt)
                .set(Message::getReadAt, LocalDateTime.now()));
    }

    private Long peerId(Message message, Long userId) {
        return userId.equals(message.getSenderId()) ? message.getReceiverId() : message.getSenderId();
    }

    private Map<String, Object> toMessageRecord(Message message, User sender, User receiver) {
        Map<String, Object> record = new HashMap<>();
        record.put("id", message.getId());
        record.put("from", sender != null ? sender.getUsername() : null);
        record.put("to", receiver != null ? receiver.getUsername() : null);
        record.put("content", message.getContent());
        record.put("message", message.getContent());
        record.put("time", message.getCreateTime());
        record.put("createdAt", message.getCreateTime());
        record.put("senderId", message.getSenderId());
        record.put("receiverId", message.getReceiverId());
        record.put("senderUser", toPublicUser(sender));
        record.put("receiverUser", toPublicUser(receiver));
        return record;
    }

    private Map<String, Object> toConversationRecord(Long peerId, User peer, Message lastMessage) {
        Map<String, Object> record = new HashMap<>();
        record.put("peer", peer != null ? peer.getUsername() : null);
        record.put("peerUsername", peer != null ? peer.getUsername() : null);
        record.put("peerId", peerId.toString());
        record.put("peerUser", toPublicUser(peer));
        record.put("lastMessage", lastMessage.getContent());
        record.put("lastContent", lastMessage.getContent());
        record.put("lastTime", lastMessage.getCreateTime());
        record.put("updatedAt", lastMessage.getCreateTime());
        return record;
    }

    private Map<String, Object> toPublicUser(User user) {
        if (user == null) {
            return null;
        }
        Map<String, Object> data = new HashMap<>();
        data.put("id", user.getId());
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("avatar", user.getAvatar());
        return data;
    }

    private record ChatMessage(String id, String senderId, String content, java.time.LocalDateTime createdAt) {}
}

