package com.smart.gateway.security;

import com.auth0.jwt.interfaces.DecodedJWT;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthenticationFilterTest {

    private AuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new AuthenticationFilter(
                mock(GatewayJwtService.class), mock(ReactiveStringRedisTemplate.class), new ObjectMapper()
        );
    }

    @Test
    void shouldRejectInternalApi() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/internal/products/skus/1")
        );

        filter.filter(exchange, ignored -> Mono.empty()).block();

        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
    }

    @Test
    void shouldRequireTokenForProtectedRequest() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/admin/products")
        );

        filter.filter(exchange, ignored -> Mono.empty()).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void shouldRemoveSpoofedUserHeadersFromPublicRequest() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/open/products/search")
                        .header("X-User-Id", "forged")
                        .header("X-Permissions", "*")
        );
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, current -> {
            forwarded.set(current);
            return Mono.empty();
        }).block();

        assertNull(forwarded.get().getRequest().getHeaders().getFirst("X-User-Id"));
        assertNull(forwarded.get().getRequest().getHeaders().getFirst("X-Permissions"));
    }

    @Test
    void shouldReturnServiceUnavailableWhenSessionStoreFails() {
        GatewayJwtService jwtService = mock(GatewayJwtService.class);
        ReactiveStringRedisTemplate redisTemplate = mock(ReactiveStringRedisTemplate.class);
        ReactiveValueOperations<String, String> operations = mock(ReactiveValueOperations.class);
        DecodedJWT jwt = mock(DecodedJWT.class);
        when(jwtService.verify("valid-token")).thenReturn(jwt);
        when(jwt.getId()).thenReturn("token-1");
        when(jwt.getSubject()).thenReturn("1");
        when(redisTemplate.opsForValue()).thenReturn(operations);
        when(operations.get("auth:access:token-1"))
                .thenReturn(Mono.error(new RedisConnectionFailureException("Redis unavailable")));
        AuthenticationFilter authenticationFilter = new AuthenticationFilter(
                jwtService, redisTemplate, new ObjectMapper()
        );
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer valid-token")
        );

        authenticationFilter.filter(exchange, ignored -> Mono.empty()).block();

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exchange.getResponse().getStatusCode());
    }

    @Test
    void shouldRejectWhenSessionWasLost() {
        GatewayJwtService jwtService = mock(GatewayJwtService.class);
        ReactiveStringRedisTemplate redisTemplate = mock(ReactiveStringRedisTemplate.class);
        ReactiveValueOperations<String, String> operations = mock(ReactiveValueOperations.class);
        DecodedJWT jwt = mock(DecodedJWT.class);
        when(jwtService.verify("valid-token")).thenReturn(jwt);
        when(jwt.getId()).thenReturn("token-1");
        when(jwt.getSubject()).thenReturn("1");
        when(redisTemplate.opsForValue()).thenReturn(operations);
        when(operations.get("auth:access:token-1")).thenReturn(Mono.empty());
        AuthenticationFilter authenticationFilter = new AuthenticationFilter(
                jwtService, redisTemplate, new ObjectMapper()
        );
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer valid-token")
        );

        authenticationFilter.filter(exchange, ignored -> Mono.empty()).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }
}
