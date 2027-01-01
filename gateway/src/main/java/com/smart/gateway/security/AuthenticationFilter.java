package com.smart.gateway.security;

import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.smart.common.api.ApiResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.lettuce.core.RedisException;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

@Component
public class AuthenticationFilter implements GlobalFilter, Ordered {

    private static final String SESSION_PREFIX = "auth:access:";
    private static final String LOGIN_PATH = "/api/auth/login";
    private static final String USER_ID_HEADER = "X-User-Id";
    private static final String USERNAME_HEADER = "X-Username";
    private static final String ROLES_HEADER = "X-Roles";
    private static final String PERMISSIONS_HEADER = "X-Permissions";

    private final GatewayJwtService jwtService;
    private final ReactiveStringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public AuthenticationFilter(
            GatewayJwtService jwtService,
            ReactiveStringRedisTemplate redisTemplate,
            ObjectMapper objectMapper
    ) {
        this.jwtService = jwtService;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        if (isPublicRequest(request, path)) {
            return chain.filter(sanitize(exchange));
        }
        if (path.startsWith("/api/internal/")) {
            return writeError(exchange, HttpStatus.FORBIDDEN, "INTERNAL_API", "内部接口不对外开放");
        }

        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return unauthorized(exchange);
        }

        DecodedJWT jwt;
        try {
            jwt = jwtService.verify(authorization.substring(7));
        } catch (JWTVerificationException | IllegalArgumentException exception) {
            return unauthorized(exchange);
        }
        if (jwt.getId() == null || jwt.getSubject() == null) {
            return unauthorized(exchange);
        }

        return Mono.defer(() -> redisTemplate.opsForValue().get(SESSION_PREFIX + jwt.getId()))
                .switchIfEmpty(Mono.error(new InvalidSessionException()))
                .onErrorResume(this::isSessionStoreUnavailable,
                        exception -> Mono.error(new SessionStoreUnavailableException(exception)))
                .flatMap(userId -> {
                    if (!userId.equals(jwt.getSubject())) {
                        return unauthorized(exchange);
                    }

                    if (requiresMember(request)
                            && !"MEMBER".equals(jwt.getClaim("userType").asString())) {
                        return writeError(
                                exchange,
                                HttpStatus.FORBIDDEN,
                                "MEMBER_REQUIRED",
                                "该功能仅面向普通会员"
                        );
                    }

                    String requiredPermission = requiredPermission(request);
                    List<String> permissions = jwt.getClaim("permissions").asList(String.class);
                    if (requiredPermission != null && !hasPermission(permissions, requiredPermission)) {
                        return writeError(
                                exchange,
                                HttpStatus.FORBIDDEN,
                                "FORBIDDEN",
                                "没有执行该操作的权限"
                        );
                    }
                    return chain.filter(withUserHeaders(exchange, jwt, userId, permissions));
                })
                .onErrorResume(InvalidSessionException.class, exception -> unauthorized(exchange))
                .onErrorResume(SessionStoreUnavailableException.class, exception -> writeError(
                        exchange,
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "AUTH_SERVICE_UNAVAILABLE",
                        "登录状态暂时无法校验，请稍后重试"
                ));
    }

    @Override
    public int getOrder() {
        return -100;
    }

    private boolean isPublicRequest(ServerHttpRequest request, String path) {
        return request.getMethod() == HttpMethod.OPTIONS
                || path.startsWith("/actuator")
                || path.startsWith("/api/open/")
                || (LOGIN_PATH.equals(path) && request.getMethod() == HttpMethod.POST)
                || (("/api/member/auth/register".equals(path) || "/api/member/auth/login".equals(path))
                    && request.getMethod() == HttpMethod.POST);
    }

    private boolean requiresMember(ServerHttpRequest request) {
        String path = request.getURI().getPath();
        return path.startsWith("/api/member/") || path.startsWith("/api/cart") || path.startsWith("/api/orders");
    }

    private String requiredPermission(ServerHttpRequest request) {
        String path = request.getURI().getPath();
        if (path.startsWith("/api/admin/users")) {
            return "system:user";
        }

        if (path.startsWith("/api/admin/inspections")) {
            return readOnly(request) ? "inspection:view" : "inspection:manage";
        }

        String domain = null;
        if (path.startsWith("/api/admin/products") || path.startsWith("/api/admin/files") || path.startsWith("/api/admin/skus")) {
            domain = "product";
        } else if (path.startsWith("/api/admin/categories")) {
            domain = "category";
        } else if (path.startsWith("/api/admin/brands")) {
            domain = "brand";
        } else if (path.startsWith("/api/admin/inventory") || path.startsWith("/api/admin/warehouses")) {
            domain = "inventory";
        }
        if (domain == null) {
            return null;
        }

        return domain + (readOnly(request) ? ":view" : ":manage");
    }

    private boolean readOnly(ServerHttpRequest request) {
        return request.getMethod() == HttpMethod.GET || request.getMethod() == HttpMethod.HEAD;
    }

    private boolean hasPermission(List<String> permissions, String requiredPermission) {
        return permissions != null
                && (permissions.contains("*") || permissions.contains(requiredPermission));
    }

    private ServerWebExchange withUserHeaders(
            ServerWebExchange exchange,
            DecodedJWT jwt,
            String userId,
            List<String> permissions
    ) {
        List<String> roles = jwt.getClaim("roles").asList(String.class);
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.set(USER_ID_HEADER, userId);
                    headers.set(USERNAME_HEADER, jwt.getClaim("username").asString());
                    headers.set(ROLES_HEADER, String.join(",", roles == null ? List.of() : roles));
                    headers.set(PERMISSIONS_HEADER, String.join(",", permissions == null ? List.of() : permissions));
                })
                .build();
        return exchange.mutate().request(request).build();
    }

    private ServerWebExchange sanitize(ServerWebExchange exchange) {
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(USER_ID_HEADER);
                    headers.remove(USERNAME_HEADER);
                    headers.remove(ROLES_HEADER);
                    headers.remove(PERMISSIONS_HEADER);
                })
                .build();
        return exchange.mutate().request(request).build();
    }

    private boolean isSessionStoreUnavailable(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof DataAccessException || current instanceof RedisException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        return writeError(exchange, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "登录状态无效或已过期");
    }

    private Mono<Void> writeError(
            ServerWebExchange exchange,
            HttpStatus status,
            String code,
            String message
    ) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        try {
            byte[] body = objectMapper.writeValueAsBytes(ApiResponse.error(code, message));
            DataBuffer buffer = response.bufferFactory().wrap(body);
            return response.writeWith(Mono.just(buffer));
        } catch (JsonProcessingException exception) {
            return response.setComplete();
        }
    }

    private static final class SessionStoreUnavailableException extends RuntimeException {
        private SessionStoreUnavailableException(Throwable cause) {
            super(cause);
        }
    }

    private static final class InvalidSessionException extends RuntimeException {
    }
}
