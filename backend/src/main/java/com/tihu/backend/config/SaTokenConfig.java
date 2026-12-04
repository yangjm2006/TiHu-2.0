package com.tihu.backend.config;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SaTokenConfig implements WebMvcConfigurer {
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handler -> {
            var request = SaHolder.getRequest();
            String path = request.getRequestPath();
            String method = request.getMethod();
            if (isPublic(path, method)) {
                return;
            }

            StpUtil.checkLogin();
            if (path.matches("/api/[^/]+/admin(?:/.*)?")) {
                StpUtil.checkRole("ADMIN");
            }
        })).addPathPatterns("/api/**");
    }

    private static boolean isPublic(String path, String method) {
        if ("POST".equals(method)) {
            return path.equals("/api/users/login") || path.equals("/api/users/register")
                    || path.equals("/api/account/password-reset/code") || path.equals("/api/account/password-reset");
        }
        return "GET".equals(method) && (
                path.equals("/api/books") || path.startsWith("/api/books/")
                || path.equals("/api/account/mail-status")
                || path.equals("/api/tags")
                || path.equals("/api/lake/catch")
                || path.equals("/api/book-lists/public")
                || path.matches("/api/book-lists/public/\\d+")
                || path.matches("/api/discussion/posts(?:/\\d+(?:/comments(?:/\\d+/replies)?)?)?"));
    }
}
