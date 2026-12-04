package com.tihu.backend.service;

import cn.dev33.satoken.secure.BCrypt;
import cn.dev33.satoken.stp.StpUtil;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.common.Constants;
import com.tihu.backend.entity.User;
import com.tihu.backend.mapper.UserMapper;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.UUID;

@Service
public class AccountEmailService {
    private static final String BIND = "bind";
    private static final String RESET = "reset";
    private final JdbcClient jdbc;
    private final UserMapper users;
    private final VerificationMail mail;

    public AccountEmailService(JdbcClient jdbc, UserMapper users, VerificationMail mail) {
        this.jdbc = jdbc;
        this.users = users;
        this.mail = mail;
    }

    public Status status(long userId) {
        Binding binding = binding(userId);
        return new Status(mail.enabled(), binding == null ? null : binding.address());
    }

    public void requestBinding(long userId, String address, String password, String ip) {
        mail.limitRequests(ip);
        String email = normalize(address);
        User user = users.selectById(userId);
        requirePassword(user, password);
        String context = context(user, binding(userId));
        if (!mail.reserveAddress(BIND, email)) {
            throw new ApiException(429, "验证码发送过于频繁，请稍后再试");
        }
        mail.enqueue(() -> mail.sendCode(BIND, "验证邮箱", email, context));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Status bind(long userId, String address, String password, String code, String ip) {
        mail.limitConfirmations(ip);
        String email = normalize(address);
        User user = users.lockById(userId);
        StpUtil.checkLogin();
        requirePassword(user, password);
        Binding current = binding(userId);
        mail.claimCode(BIND, email, context(user, current), code);

        try {
            String bindingId = UUID.randomUUID().toString();
            String sql = current == null
                    ? "INSERT INTO account_email (user_id, address, binding_id) VALUES (:id, :email, :bindingId)"
                    : """
                            UPDATE account_email
                            SET address = :email, binding_id = :bindingId, verified_at = CURRENT_TIMESTAMP
                            WHERE user_id = :id
                            """;
            jdbc.sql(sql).param("id", userId).param("email", email).param("bindingId", bindingId).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(409, "此邮箱已绑定其他账号");
        }
        return new Status(true, email);
    }

    public void requestReset(String address, String ip) {
        mail.limitRequests(ip);
        String email = normalize(address);
        if (!mail.reserveAddress(RESET, email)) {
            return;
        }

        // The HTTP response does not wait for user lookup or SMTP delivery.
        mail.enqueue(() -> {
            Long id = findOwner(email);
            if (id == null) return;
            User user = users.selectById(id);
            Binding current = binding(id);
            if (usable(user) && current != null && email.equals(current.address())) {
                mail.sendCode(RESET, "重置密码", email, context(user, current));
            }
        });
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reset(String address, String code, String password, String ip) {
        mail.limitConfirmations(ip);
        String email = normalize(address);
        if (password == null || !Constants.PASSWORD_PATTERN.matcher(password).matches()) {
            throw new ApiException(400, "新密码必须为6-12位，包含数字和英文字符");
        }

        Long id = findOwner(email);
        if (id == null) throw VerificationMail.invalidCode();
        User user = users.lockById(id);
        Binding current = binding(id);
        if (!usable(user) || current == null || !email.equals(current.address())) {
            throw VerificationMail.invalidCode();
        }
        mail.claimCode(RESET, email, context(user, current), code);

        users.updatePasswordHash(id, BCrypt.hashpw(password));
        StpUtil.kickout(id);
    }

    private Binding binding(long userId) {
        return jdbc.sql("SELECT address, binding_id FROM account_email WHERE user_id = :id")
                .param("id", userId)
                .query((row, index) -> new Binding(row.getString("address"), row.getString("binding_id")))
                .optional().orElse(null);
    }

    private Long findOwner(String email) {
        return jdbc.sql("SELECT user_id FROM account_email WHERE address = :email")
                .param("email", email).query(Long.class).optional().orElse(null);
    }

    private static String normalize(String address) {
        if (address == null) throw invalidEmail();
        String email = address.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 100 || !email.matches("[!-~]+") || email.indexOf('@') <= 0
                || !email.substring(email.indexOf('@') + 1).contains(".")) {
            throw invalidEmail();
        }
        try {
            InternetAddress parsed = new InternetAddress(email, true);
            parsed.validate();
            if (!email.equals(parsed.getAddress())) throw invalidEmail();
        } catch (AddressException e) {
            throw invalidEmail();
        }
        return email;
    }

    private static ApiException invalidEmail() {
        return new ApiException(400, "请输入有效的邮箱地址");
    }

    private static boolean usable(User user) {
        return user != null && !user.hasActiveBan(LocalDateTime.now());
    }

    private static void requirePassword(User user, String password) {
        if (!usable(user)) throw new ApiException(403, "当前账号无法验证邮箱");
        if (password == null || password.length() > 72 || !BCrypt.checkpw(password, user.getPassword())) {
            throw new ApiException(400, "当前密码错误");
        }
    }

    private static String context(User user, Binding binding) {
        // Changing the password or replacing the binding invalidates pending codes.
        return user.getId() + ":" + user.getPassword() + ":" + (binding == null ? "" : binding.id());
    }

    private record Binding(String address, String id) {}

    public record Status(boolean enabled, String address) {}
}
