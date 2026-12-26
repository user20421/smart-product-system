package com.smart.order.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.common.exception.BusinessException;
import feign.FeignException;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.concurrent.TimeoutException;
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
        } catch (NoFallbackAvailableException exception) {
            if (isTimeout(exception)) {
                throw new BusinessException("REMOTE_TIMEOUT", serviceName + "响应超时", HttpStatus.GATEWAY_TIMEOUT);
            }
            if (isBlockException(exception)) {
                throw new BusinessException(
                        "CIRCUIT_BREAKER_OPEN",
                        serviceName + "暂时不可用，请稍后重试",
                        HttpStatus.SERVICE_UNAVAILABLE
                );
            }
            if (exception.getCause() instanceof FeignException feignException) {
                throw translate(feignException, serviceName);
            }
            throw new BusinessException("REMOTE_SERVICE_UNAVAILABLE", serviceName + "暂时不可用", HttpStatus.SERVICE_UNAVAILABLE);
        } catch (RuntimeException exception) {
            if (isBlockException(exception)) {
                throw new BusinessException(
                        "CIRCUIT_BREAKER_OPEN",
                        serviceName + "暂时不可用，请稍后重试",
                        HttpStatus.SERVICE_UNAVAILABLE
                );
            }
            if (!isTimeout(exception)) {
                throw exception;
            }
            throw new BusinessException("REMOTE_TIMEOUT", serviceName + "响应超时", HttpStatus.GATEWAY_TIMEOUT);
        }
    }

    public void run(Runnable runnable, String serviceName) {
        try {
            runnable.run();
        } catch (FeignException exception) {
            throw translate(exception, serviceName);
        } catch (NoFallbackAvailableException exception) {
            if (isTimeout(exception)) {
                throw new BusinessException("REMOTE_TIMEOUT", serviceName + "响应超时", HttpStatus.GATEWAY_TIMEOUT);
            }
            if (isBlockException(exception)) {
                throw new BusinessException(
                        "CIRCUIT_BREAKER_OPEN",
                        serviceName + "暂时不可用，请稍后重试",
                        HttpStatus.SERVICE_UNAVAILABLE
                );
            }
            if (exception.getCause() instanceof FeignException feignException) {
                throw translate(feignException, serviceName);
            }
            throw new BusinessException("REMOTE_SERVICE_UNAVAILABLE", serviceName + "暂时不可用", HttpStatus.SERVICE_UNAVAILABLE);
        } catch (RuntimeException exception) {
            if (isBlockException(exception)) {
                throw new BusinessException(
                        "CIRCUIT_BREAKER_OPEN",
                        serviceName + "暂时不可用，请稍后重试",
                        HttpStatus.SERVICE_UNAVAILABLE
                );
            }
            if (!isTimeout(exception)) {
                throw exception;
            }
            throw new BusinessException("REMOTE_TIMEOUT", serviceName + "响应超时", HttpStatus.GATEWAY_TIMEOUT);
        }
    }

    private boolean isBlockException(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof BlockException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private boolean isTimeout(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof TimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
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
