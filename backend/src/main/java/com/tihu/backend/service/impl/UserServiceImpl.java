package com.tihu.backend.service.impl;

import cn.dev33.satoken.secure.BCrypt;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.common.Constants;
import com.tihu.backend.entity.Book;
import com.tihu.backend.dto.UserDTO;
import com.tihu.backend.entity.Comment;
import com.tihu.backend.entity.User;
import com.tihu.backend.mapper.BookMapper;
import com.tihu.backend.mapper.UserMapper;
import com.tihu.backend.service.UserService;
import com.tihu.backend.service.BookListService;
import com.tihu.backend.service.CommentService;
import com.tihu.backend.service.FollowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 用户Service实现
 */
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    // user.bio 为 VARCHAR(500)
    private static final int BIO_MAX_LENGTH = 500;
    // 前端上传前会把头像压缩为 256px 的 JPEG，通常在 40KB 以内；此处留足余量
    private static final int AVATAR_MAX_LENGTH = 400_000;

    @Value("${tihu.admin-invite-code:}")
    private String adminInviteCode;


    @Autowired(required = false)
    private CommentService commentService;

    @Autowired(required = false)
    private BookListService bookListService;

    @Autowired(required = false)
    private FollowService followService;

    @Autowired(required = false)
    private BookMapper bookMapper;

    /**
     * 用户注册
     */
    @Override
    public User register(String username, String password, String inviteCode) throws Exception {
        username = validateUsername(username);
        
        // 检查用户名唯一性
        User existing = this.getUserByUsername(username);
        if (existing != null) {
            throw new ApiException(409, "用户名已存在");
        }
        
        // 验证密码
        if (!StringUtils.hasText(password)) {
            throw new ApiException(400, "密码不能为空");
        }
        password = password.trim();
        if (!Constants.PASSWORD_PATTERN.matcher(password).matches()) {
            throw new ApiException(400, "密码必须为6-12位，包含数字和英文字符");
        }
        
        User user = new User();
        user.setUsername(username);
        user.setPassword(BCrypt.hashpw(password));
        
        // 判断是否注册为管理员
        if (StringUtils.hasText(adminInviteCode) && adminInviteCode.equals(inviteCode)) {
            user.setRole(Constants.ROLE_ADMIN);
        } else {
            user.setRole(Constants.ROLE_USER);
        }
        
        user.setStatus(0); // 正常状态
        user.setIsDeleted(0);
        
        this.save(user);
        return user;
    }

    /**
     * 用户登录
     */
    @Override
    @Transactional
    public User login(String username, String password) throws Exception {
        if (!StringUtils.hasText(username) || !StringUtils.hasText(password)) {
            throw new ApiException(400, "用户名或密码不能为空");
        }
        username = username.trim();
        password = password.trim();

        User user = this.baseMapper.lockByUsername(username);
        if (user == null || !BCrypt.checkpw(password, user.getPassword())) {
            throw new ApiException(401, "用户名或密码错误");
        }
        if (user.hasActiveBan(LocalDateTime.now())) {
            Map<String, Object> data = new HashMap<>();
            data.put("bannedUntil", user.getBanExpireTime());
            data.put("banExpireTime", user.getBanExpireTime());
            data.put("until", user.getBanExpireTime());
            data.put("unbanTime", user.getBanExpireTime());
            throw new ApiException(403, "该用户已被封禁", data);
        }
        if (Integer.valueOf(1).equals(user.getStatus())) {
            clearBanState(user.getId());
            user.setStatus(0);
            user.setBanExpireTime(null);
        }
        StpUtil.login(user.getId());

        return user;
    }

    /**
     * 按用户名查询用户
     */
    @Override
    public User getUserByUsername(String username) {
        return this.baseMapper.selectByUsername(username);
    }

    /**
     * 修改密码
     */
    @Override
    @Transactional
    public void updatePassword(Long userId, String oldPassword, String newPassword) throws Exception {
        User user = this.baseMapper.lockById(userId);
        StpUtil.checkLogin();
        if (user == null) {
            throw new ApiException(404, "用户不存在");
        }

        this.baseMapper.updatePasswordHash(userId, changedPasswordHash(user, oldPassword, newPassword));
    }

    private static String changedPasswordHash(User user, String oldPassword, String newPassword) {
        if (!StringUtils.hasText(oldPassword) || !StringUtils.hasText(newPassword)) {
            throw new ApiException(400, "旧密码和新密码不能为空");
        }
        if (!BCrypt.checkpw(oldPassword.trim(), user.getPassword())) {
            throw new ApiException(401, "旧密码错误");
        }
        String password = newPassword.trim();
        if (!Constants.PASSWORD_PATTERN.matcher(password).matches()) {
            throw new ApiException(400, "新密码必须为6-12位，包含数字和英文字符");
        }
        return BCrypt.hashpw(password);
    }

    /**
     * 修改用户名
     */
    @Override
    public void updateUsername(Long userId, String newUsername) throws Exception {
        newUsername = validateUsername(newUsername);
        
        User existing = this.getUserByUsername(newUsername);
        if (existing != null && !existing.getId().equals(userId)) {
            throw new ApiException(409, "用户名已存在");
        }
        
        User user = this.getById(userId);
        if (user == null) {
            throw new ApiException(404, "用户不存在");
        }
        
        lambdaUpdate().eq(User::getId, userId).set(User::getUsername, newUsername).update();
    }

    @Override
    @Transactional
    public User updateProfile(Long userId, String currentUsername, String newUsername, String oldPassword,
                              String newPassword, String avatar, String bio) throws Exception {
        User user = this.baseMapper.lockById(userId);
        StpUtil.checkLogin();
        if (user == null) {
            throw new ApiException(404, "用户不存在");
        }
        if (StringUtils.hasText(currentUsername) && !user.getUsername().equals(currentUsername.trim())) {
            throw new ApiException(403, "只能修改当前登录用户资料");
        }

        if (StringUtils.hasText(newUsername) && !newUsername.trim().equals(user.getUsername())) {
            String finalUsername = validateUsername(newUsername);
            User existing = this.getUserByUsername(finalUsername);
            if (existing != null && !existing.getId().equals(userId)) {
                throw new ApiException(409, "用户名已存在");
            }
            user.setUsername(finalUsername);
        }

        if (StringUtils.hasText(newPassword)) {
            user.setPassword(changedPasswordHash(user, oldPassword, newPassword));
        }

        if (avatar != null) {
            String image = avatar.trim();
            if (image.length() > AVATAR_MAX_LENGTH) {
                throw new ApiException(400, "头像图片过大，请换一张较小的图片");
            }
            user.setAvatar(image);
        }

        if (bio != null) {
            String text = bio.trim();
            if (text.length() > BIO_MAX_LENGTH) {
                throw new ApiException(400, "个人简介最多 " + BIO_MAX_LENGTH + " 个字");
            }
            user.setBio(text);
        }

        this.updateById(user);
        return this.getById(userId);
    }

    private static String validateUsername(String username) {
        if (!StringUtils.hasText(username)) {
            throw new ApiException(400, "用户名不能为空");
        }
        String name = username.trim();
        int length = name.codePointCount(0, name.length());
        if (length < Constants.USERNAME_MIN_LENGTH || length > Constants.USERNAME_MAX_LENGTH) {
            throw new ApiException(400, "用户名长度必须在2-10之间");
        }
        return name;
    }

    /**
     * 封禁用户
     */
    @Override
    @Transactional
    public void banUser(Long userId, Long banDurationSeconds) {
        if (banDurationSeconds == null || banDurationSeconds <= 0) {
            throw new ApiException(400, "封禁时长必须大于零");
        }
        LocalDateTime expiry;
        try {
            expiry = LocalDateTime.now().plusSeconds(banDurationSeconds);
        } catch (DateTimeException | ArithmeticException e) {
            throw new ApiException(400, "封禁时长超出范围");
        }
        setBanState(baseMapper.lockById(userId), expiry);
    }

    /**
     * 解封用户
     */
    @Override
    public void unbanUser(Long userId) {
        User user = this.getById(userId);
        if (user == null) {
            throw new ApiException(404, "用户不存在");
        }

        clearBanState(userId);
    }

    @Override
    @Transactional
    public void banUserByUsername(String username, String until) {
        LocalDateTime expiry;
        try {
            expiry = StringUtils.hasText(until)
                    ? LocalDateTime.parse(until.trim()) : LocalDateTime.now().plusDays(7);
        } catch (DateTimeException e) {
            throw new ApiException(400, "封禁截止时间格式错误");
        }
        setBanState(baseMapper.lockByUsername(username), expiry);
    }

    @Override
    public void unbanUserByUsername(String username) {
        User user = this.getUserByUsername(username);
        if (user == null) {
            throw new ApiException(404, "用户不存在");
        }

        clearBanState(user.getId());
    }

    private void clearBanState(Long userId) {
        baseMapper.updateBan(userId, 0, null);
    }

    private void setBanState(User user, LocalDateTime expiry) {
        if (user == null) {
            throw new ApiException(404, "用户不存在");
        }
        if (Constants.ROLE_ADMIN.equals(user.getRole())) {
            throw new ApiException(403, "无法封禁管理员账号");
        }
        if (!expiry.isAfter(LocalDateTime.now()) || expiry.getYear() > 9999) {
            throw new ApiException(400, "封禁截止时间无效");
        }
        baseMapper.updateBan(user.getId(), 1, expiry);
        // Login takes the same user-row lock. Invalidate existing sessions before releasing it.
        StpUtil.kickout(user.getId());
    }

    @Override
    @Transactional
    public void grantAdminByUsername(String username) {
        User user = baseMapper.lockByUsername(username);
        if (user == null) {
            throw new ApiException(404, "用户不存在");
        }
        if (user.hasActiveBan(LocalDateTime.now())) {
            throw new ApiException(409, "请先解封该用户，再授予管理员权限");
        }
        lambdaUpdate().eq(User::getId, user.getId()).set(User::getRole, Constants.ROLE_ADMIN).update();
    }

    /**
     * 获取用户主页信息（包含评论、书单、关注等）
     */
    @Override
    public Object getUserProfile(String username) {
        User user = this.getUserByUsername(username);
        if (user == null) {
            return null;
        }

        // 构建返回对象
        java.util.Map<String, Object> profile = new java.util.HashMap<>();
        profile.put("id", user.getId());
        profile.put("userId", user.getId());
        profile.put("username", user.getUsername());
        profile.put("userInfo", UserDTO.from(user));

        // 获取该用户的评论列表（时间倒序）
        java.util.List<?> comments = new java.util.ArrayList<>();
        if (commentService != null) {
            try {
                // 获取用户评论
                LambdaQueryWrapper<Comment> commentQueryWrapper = new LambdaQueryWrapper<>();
                commentQueryWrapper.eq(Comment::getUserId, user.getId())
                        .eq(Comment::getIsDeleted, 0)
                        .orderByDesc(Comment::getCreateTime);
                comments = commentService.list(commentQueryWrapper).stream()
                        .map(comment -> toProfileCommentRecord(comment, user))
                        .toList();
            } catch (Exception e) {
                // 忽略异常，使用空列表
            }
        }
        profile.put("comments", comments);

        // 获取该用户对当前访问者可见的书单列表
        java.util.List<?> bookLists = new java.util.ArrayList<>();
        if (bookListService != null) {
            try {
                Long currentUserId = Long.parseLong(StpUtil.getLoginId().toString());
                Object visibleBookLists = bookListService.getProfileBookLists(user.getId(), currentUserId);
                if (visibleBookLists instanceof java.util.List<?> list) {
                    bookLists = list;
                }
            } catch (Exception e) {
                // 忽略异常，使用空列表
            }
        }
        profile.put("bookLists", bookLists);

        // 获取关注数和粉丝数
        long followingCount = 0L;
        long followerCount = 0L;
        if (followService != null) {
            followingCount = followService.getFolloweeCount(user.getId());
            followerCount = followService.getFollowerCount(user.getId());
        }
        profile.put("followingCount", followingCount);
        profile.put("followerCount", followerCount);

        // 检查当前登录用户是否已关注
        boolean followedByCurrentUser = false;
        try {
            Long currentUserId = Long.parseLong(StpUtil.getLoginId().toString());
            if (followService != null && !currentUserId.equals(user.getId())) {
                followedByCurrentUser = followService.isFollowing(currentUserId, user.getId());
            }
        } catch (Exception e) {
            // 未登录，默认false
        }
        profile.put("followedByCurrentUser", followedByCurrentUser);

        return profile;
    }

    private Map<String, Object> toProfileCommentRecord(Comment comment, User user) {
        Book book = bookMapper == null ? null : bookMapper.selectById(comment.getBookId());

        Map<String, Object> record = new HashMap<>();
        record.put("id", comment.getId());
        record.put("commentId", comment.getId());
        record.put("userId", comment.getUserId());
        record.put("username", user.getUsername());
        record.put("user", user.getUsername());
        record.put("bookId", comment.getBookId());
        record.put("bookTitle", book == null ? null : book.getTitle());
        record.put("content", comment.getContent());
        record.put("text", comment.getContent());
        record.put("createTime", comment.getCreateTime());
        record.put("time", comment.getCreateTime());
        record.put("createdAt", comment.getCreateTime());
        record.put("parentId", comment.getParentCommentId());
        record.put("parentCommentId", comment.getParentCommentId());
        if (book != null) {
            Map<String, Object> bookInfo = new HashMap<>();
            bookInfo.put("id", book.getId());
            bookInfo.put("bookId", book.getId());
            bookInfo.put("title", book.getTitle());
            bookInfo.put("bookTitle", book.getTitle());
            record.put("bookInfo", bookInfo);
        }
        return record;
    }

    /**
     * 获取管理员封禁列表
     */
    @Override
    public Page<User> getBanList(int page, int size) {
        var query = new LambdaQueryWrapper<User>()
                .select(User::getUsername, User::getBanExpireTime)
                .eq(User::getStatus, 1)
                .and(ban -> ban.isNull(User::getBanExpireTime).or().gt(User::getBanExpireTime, LocalDateTime.now()))
                .orderByAsc(User::getBanExpireTime, User::getId);
        return page(new Page<>(Math.max(1, page), Math.clamp(size, 1, 1000)), query);
    }
}
