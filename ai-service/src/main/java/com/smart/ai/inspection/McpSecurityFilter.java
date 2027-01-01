package com.smart.ai.inspection;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.common.api.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class McpSecurityFilter extends OncePerRequestFilter {

    private final String expectedToken;
    private final ObjectMapper objectMapper;

    public McpSecurityFilter(String expectedToken, ObjectMapper objectMapper) {
        if (!StringUtils.hasText(expectedToken)) {
            throw new IllegalArgumentException("MCP服务凭证不能为空");
        }
        this.expectedToken = expectedToken;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String supplied = request.getHeader("X-Internal-Token");
        boolean authenticated = supplied != null && MessageDigest.isEqual(
                expectedToken.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)
        );
        if (!authenticated) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(
                    response.getWriter(), ApiResponse.error("MCP_UNAUTHORIZED", "MCP身份验证失败")
            );
            return;
        }
        filterChain.doFilter(request, response);
    }
}
