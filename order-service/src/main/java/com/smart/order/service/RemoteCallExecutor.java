package com.smart.order.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.common.exception.BusinessException;
import feign.FeignException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.function.Supplier;

@Component
public class RemoteCallExecutor {

    private final ObjectMapper objectMapper;

    public RemoteCallExecutor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public <T> T call(Supplier<T> supplier, String serviceName) {
        try {
            return supplier.get();
        } catch (FeignException exception) {
            throw translate(exception, serviceName);
        }
    }

    public void run(Runnable runnable, String serviceName) {
        try {
            runnable.run();
        } catch (FeignException exception) {
            throw translate(exception, serviceName);
        }
    }

    private BusinessException translate(FeignException exception, String serviceName) {
        String code = "REMOTE_SERVICE_UNAVAILABLE";
        String message = serviceName + "暂时不可用";
        String content = exception.contentUTF8();
        if (StringUtils.hasText(content)) {
            try {
                JsonNode body = objectMapper.readTree(content);
                if (body.hasNonNull("code")) {
                    code = body.get("code").asText();
                }
                if (body.hasNonNull("message")) {
                    message = body.get("message").asText();
                }
            } catch (JsonProcessingException ignored) {
                message = serviceName + "返回了无法识别的响应";
            }
        }
        HttpStatus status = HttpStatus.resolve(exception.status());
        return new BusinessException(code, message, status == null ? HttpStatus.SERVICE_UNAVAILABLE : status);
    }
}
