package com.smart.ai.inspection;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.common.security.InternalServiceSecurity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@Configuration
public class McpSecurityConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "spring.ai.mcp.server", name = "enabled", havingValue = "true")
    public FilterRegistrationBean<McpSecurityFilter> mcpSecurityFilter(
            ObjectMapper objectMapper,
            @Value("${security.internal.token:" + InternalServiceSecurity.DEFAULT_TOKEN + "}") String token
    ) {
        FilterRegistrationBean<McpSecurityFilter> registration = new FilterRegistrationBean<>(
                new McpSecurityFilter(token, objectMapper)
        );
        registration.addUrlPatterns("/mcp/sse", "/mcp/message");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 5);
        return registration;
    }
}
