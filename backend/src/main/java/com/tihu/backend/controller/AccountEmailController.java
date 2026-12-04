package com.tihu.backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.tihu.backend.common.Result;
import com.tihu.backend.service.AccountEmailService;
import com.tihu.backend.service.VerificationMail;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/account")
public class AccountEmailController {
    private final AccountEmailService email;
    private final VerificationMail mail;

    public AccountEmailController(AccountEmailService email, VerificationMail mail) {
        this.email = email;
        this.mail = mail;
    }

    @GetMapping("/mail-status")
    public Result capability() {
        return Result.success(Map.of("enabled", mail.enabled()));
    }

    @GetMapping("/email")
    public Result status() {
        return Result.success(email.status(StpUtil.getLoginIdAsLong()));
    }

    @PostMapping("/email/code")
    public Result requestBinding(@RequestBody BindingRequest input, HttpServletRequest request) {
        email.requestBinding(StpUtil.getLoginIdAsLong(), input.address(), input.password(), request.getRemoteAddr());
        return Result.success();
    }

    @PutMapping("/email")
    public Result bind(@RequestBody BindingRequest input, HttpServletRequest request) {
        return Result.success(email.bind(StpUtil.getLoginIdAsLong(), input.address(), input.password(),
                input.code(), request.getRemoteAddr()));
    }

    @PostMapping("/password-reset/code")
    public Result requestReset(@RequestBody ResetRequest input, HttpServletRequest request) {
        email.requestReset(input.address(), request.getRemoteAddr());
        return Result.success();
    }

    @PostMapping("/password-reset")
    public Result reset(@RequestBody ResetRequest input, HttpServletRequest request) {
        email.reset(input.address(), input.code(), input.newPassword(), request.getRemoteAddr());
        return Result.success();
    }

    public record BindingRequest(String address, String password, String code) {}

    public record ResetRequest(String address, String code, String newPassword) {}
}
