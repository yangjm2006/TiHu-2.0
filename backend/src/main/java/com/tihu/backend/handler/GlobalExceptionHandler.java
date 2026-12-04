package com.tihu.backend.handler;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotRoleException;
import com.tihu.backend.common.ApiException;
import com.tihu.backend.common.Result;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 全局异常处理器
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 处理自定义业务异常
     */
    @ExceptionHandler(ApiException.class)
    public Result handleApiException(ApiException e) {
        return Result.error(e.getCode(), e.getMessage(), e.getData());
    }

    /**
     * 处理未登录
     */
    @ExceptionHandler(NotLoginException.class)
    public Result handleNotLoginException(NotLoginException e) {
        return Result.error(401, "请先登录", null);
    }

    /**
     * 处理角色权限不足
     */
    @ExceptionHandler(NotRoleException.class)
    public Result handleNotRoleException(NotRoleException e) {
        return Result.error(403, "无管理员权限", null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result handleUnreadableRequest(HttpMessageNotReadableException e) {
        return Result.error(400, "请求体缺失或格式错误", null);
    }

    /**
     * 处理参数验证异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getAllErrors().getFirst().getDefaultMessage();
        return Result.error(400, message, null);
    }

    /**
     * 处理缺少请求参数
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result handleMissingServletRequestParameterException(MissingServletRequestParameterException e) {
        return Result.error(400, "缺少参数：" + e.getParameterName(), null);
    }

    /**
     * 处理请求参数类型错误
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException e) {
        return Result.error(400, "参数格式错误：" + e.getName(), null);
    }

    /**
     * 处理数据库唯一键冲突
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public Result handleDuplicateKeyException(DuplicateKeyException e) {
        String message = e.getMessage() != null && e.getMessage().contains("book.title")
                ? "书名已存在"
                : "数据已存在，请检查唯一字段";
        return Result.error(409, message, null);
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class, HttpRequestMethodNotSupportedException.class,
            HttpMediaTypeNotSupportedException.class})
    public ResponseEntity<Result> handleRoutingError(ErrorResponse response) {
        int status = response.getStatusCode().value();
        String message = switch (status) {
            case 405 -> "此接口不支持该请求方式";
            case 415 -> "此接口不支持该数据格式";
            default -> "找不到请求的资源";
        };
        return ResponseEntity.status(response.getStatusCode()).headers(response.getHeaders())
                .body(Result.error(status, message, null));
    }

    /**
     * 处理其他异常
     */
    @ExceptionHandler(Exception.class)
    public Result handleException(Exception e) {
        log.error("Unhandled exception", e);
        return Result.error(500, "服务器内部错误", null);
    }
}

