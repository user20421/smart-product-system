package com.smart.user.api;

import com.smart.common.security.InternalServiceSecurity;
import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

public class UserApiConfiguration {

    @Bean
    public RequestInterceptor userInternalRequestInterceptor(
            @Value("${security.internal.token:" + InternalServiceSecurity.DEFAULT_TOKEN + "}") String token,
            @Value("${spring.application.name:unknown}") String serviceName
    ) {
        return requestTemplate -> {
            requestTemplate.header(InternalServiceSecurity.TOKEN_HEADER, token);
            requestTemplate.header(InternalServiceSecurity.SERVICE_HEADER, serviceName);
        };
    }
}
