package com.smart.common.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.smart.common.exception.GlobalExceptionHandler;
import com.smart.common.security.InternalServiceSecurity;
import com.smart.common.web.security.InternalApiSecurityFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;

@AutoConfiguration
public class CommonWebAutoConfiguration {

    @Bean
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer longToStringCustomizer() {
        return builder -> builder.serializerByType(Long.class, new ToStringSerializer());
    }

    @Bean
    @ConditionalOnProperty(prefix = "security.internal", name = "enabled", havingValue = "true", matchIfMissing = true)
    public FilterRegistrationBean<InternalApiSecurityFilter> internalApiSecurityFilter(
            ObjectMapper objectMapper,
            @Value("${security.internal.token:" + InternalServiceSecurity.DEFAULT_TOKEN + "}") String token
    ) {
        FilterRegistrationBean<InternalApiSecurityFilter> registration = new FilterRegistrationBean<>(
                new InternalApiSecurityFilter(token, objectMapper)
        );
        registration.addUrlPatterns("/api/internal/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
