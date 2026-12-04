package com.tihu.backend.service;

import com.tihu.backend.common.ApiException;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Service
public class VerificationMail {
    private static final Logger log = LoggerFactory.getLogger(VerificationMail.class);
    private static final Duration CODE_TTL = Duration.ofMinutes(10);
    private static final SecureRandom RANDOM = new SecureRandom();

    private static final DefaultRedisScript<Long> TALLY = new DefaultRedisScript<>("""
            local n = redis.call('INCR', KEYS[1])
            if n == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
            return n
            """, Long.class);
    private static final DefaultRedisScript<Long> CLAIM = new DefaultRedisScript<>("""
            local value = redis.call('GET', KEYS[1])
            if not value then return 0 end
            if string.sub(value, 1, 64) == ARGV[1] then
                redis.call('DEL', KEYS[1])
                return 1
            end
            local attempts = tonumber(string.sub(value, 66)) + 1
            if attempts >= 5 then
                redis.call('DEL', KEYS[1])
            else
                redis.call('SET', KEYS[1], string.sub(value, 1, 65) .. attempts, 'KEEPTTL')
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final JavaMailSender sender;
    private final boolean enabled;
    private final String from;
    private final byte[] secret;
    private final int dailyLimit;
    private final ThreadPoolExecutor delivery = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(12));

    public VerificationMail(StringRedisTemplate redis, ObjectProvider<JavaMailSender> sender,
                            @Value("${tihu.mail.enabled}") boolean enabled,
                            @Value("${tihu.mail.secret}") String secret,
                            @Value("${tihu.mail.daily-limit}") int dailyLimit,
                            @Value("${spring.mail.host}") String host,
                            @Value("${spring.mail.username}") String from,
                            @Value("${spring.mail.password}") String smtpPassword,
                            @Value("${spring.mail.properties[mail.smtp.auth]:true}") boolean smtpAuth) {
        this.redis = redis;
        this.sender = sender.getIfAvailable();
        this.enabled = enabled;
        this.from = from;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.dailyLimit = dailyLimit;
        if (enabled && (this.sender == null || host.isBlank() || from.isBlank()
                || (smtpAuth && smtpPassword.isBlank()) || this.secret.length < 32 || dailyLimit < 1)) {
            throw new IllegalStateException("TiHu 邮箱启用后必须配置 SMTP、独立验证码密钥及发信额度");
        }
    }

    public boolean enabled() {
        return enabled;
    }

    private void requireEnabled() {
        if (!enabled) throw new ApiException(503, "邮箱服务暂未启用");
    }

    public void limitRequests(String ip) {
        requireEnabled();
        requireBudget("request-ip", ip, 8, Duration.ofMinutes(10));
    }

    public void limitConfirmations(String ip) {
        requireEnabled();
        requireBudget("confirm-ip", ip, 40, Duration.ofMinutes(10));
    }

    public boolean reserveAddress(String purpose, String address) {
        String key = "tihu:mail:" + purpose + ":" + digest(address);
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key + ":cooldown", "1", Duration.ofSeconds(60)))) {
            return false;
        }
        return withinBudget(key + ":hour", 5, Duration.ofHours(1));
    }

    public void enqueue(Runnable task) {
        try {
            delivery.execute(() -> {
                try {
                    task.run();
                } catch (RuntimeException e) {
                    log.warn("TiHu email delivery task failed ({})", e.getClass().getSimpleName());
                }
            });
        } catch (RejectedExecutionException e) {
            throw new ApiException(503, "邮件发送繁忙，请稍后重试");
        }
    }

    public void sendCode(String purpose, String action, String address, String context) {
        if (!withinBudget("tihu:mail:delivery-budget", dailyLimit, Duration.ofDays(1))) {
            return;
        }
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        String key = codeKey(purpose, address, context);
        redis.opsForValue().set(key, digest(key + "\0" + code) + ":0", CODE_TTL);
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(from, "TiHu 鹈鹕");
            helper.setTo(address);
            helper.setSubject("TiHu " + action + "验证码");
            helper.setText("你正在 TiHu " + action + "。验证码为 " + code
                    + "，10 分钟内有效，只能使用一次。若非你本人操作，可以忽略此邮件。");
            sender.send(message);
        } catch (Exception e) {
            redis.delete(key);
            log.warn("TiHu SMTP delivery was unsuccessful ({})", e.getClass().getSimpleName());
        }
    }

    public void claimCode(String purpose, String address, String context, String code) {
        if (code == null || !code.matches("[0-9]{6}")) {
            throw invalidCode();
        }
        String key = codeKey(purpose, address, context);
        if (!Long.valueOf(1).equals(redis.execute(CLAIM, List.of(key), digest(key + "\0" + code)))) {
            throw invalidCode();
        }
    }

    static ApiException invalidCode() {
        return new ApiException(400, "验证码错误或已过期");
    }

    private void requireBudget(String bucket, String identity, int limit, Duration window) {
        if (!withinBudget("tihu:mail:" + bucket + ":" + digest(identity), limit, window)) {
            throw new ApiException(429, "请求过于频繁，请稍后再试");
        }
    }

    private boolean withinBudget(String key, int limit, Duration window) {
        Long count = redis.execute(TALLY, List.of(key), Long.toString(window.toSeconds()));
        return count != null && count <= limit;
    }

    private String codeKey(String purpose, String address, String context) {
        return "tihu:mail:code:" + purpose + ":" + digest(address + "\0" + context);
    }

    private String digest(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not authenticate email challenge", e);
        }
    }

    @PreDestroy
    void shutdown() {
        delivery.shutdownNow();
    }
}
