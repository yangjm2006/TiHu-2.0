CREATE TABLE api_daily_metrics (
    metric_date DATE NOT NULL PRIMARY KEY,
    request_count BIGINT NOT NULL,
    error_count BIGINT NOT NULL,
    successful_login_count BIGINT NOT NULL
);
