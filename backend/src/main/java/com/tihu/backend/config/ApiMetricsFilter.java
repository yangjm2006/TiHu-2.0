package com.tihu.backend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class ApiMetricsFilter extends OncePerRequestFilter {
    public static final String BUSINESS_STATUS = ApiMetricsFilter.class.getName() + ".businessStatus";
    private static final Logger log = LoggerFactory.getLogger(ApiMetricsFilter.class);
    private final JdbcClient jdbc;

    public ApiMetricsFilter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !apiPath(request).startsWith("/api/") || "OPTIONS".equals(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean completed = false;
        try {
            chain.doFilter(request, response);
            completed = true;
        } finally {
            Object businessStatus = request.getAttribute(BUSINESS_STATUS);
            boolean error = !completed || response.getStatus() >= 400
                    || (businessStatus instanceof Integer code && code >= 400);
            boolean login = !error && "POST".equals(request.getMethod())
                    && "/api/users/login".equals(apiPath(request)) && Integer.valueOf(200).equals(businessStatus);
            record(error, login);
        }
    }

    private void record(boolean error, boolean login) {
        try {
            jdbc.sql("""
                    INSERT INTO api_daily_metrics
                        (metric_date, request_count, error_count, successful_login_count)
                    VALUES (CURRENT_DATE, 1, :error, :login)
                    ON DUPLICATE KEY UPDATE
                        request_count = request_count + 1,
                        error_count = error_count + :error,
                        successful_login_count = successful_login_count + :login
                    """)
                    .param("error", error ? 1 : 0)
                    .param("login", login ? 1 : 0)
                    .update();
        } catch (DataAccessException e) {
            // Metric storage errors must not replace the original API response.
            log.debug("Could not record daily API metrics: {}", e.getClass().getSimpleName());
        }
    }

    private String apiPath(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }
}
