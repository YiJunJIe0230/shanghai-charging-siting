package com.charging.server.controller;

import com.charging.server.common.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(Exception.class)
    public Map<String, Object> handle(Exception e) {
        log.error("接口处理异常", e);
        return ApiResponse.fail(500, e.getMessage() == null ? "服务器内部错误" : e.getMessage());
    }
}
