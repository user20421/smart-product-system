package com.smart.product.api;

import com.smart.common.security.InternalServiceSecurity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import feign.RequestInterceptor;

public class CatalogApiConfiguration {

    @Bean
    public RequestInterceptor catalogInternalRequestInterceptor(
            @Value("${security.internal.token:" + InternalServiceSecurity.DEFAULT_TOKEN + "}") String token,
            @Value("${spring.application.name:unknown}") String serviceName
    ) {
        return requestTemplate -> {
            requestTemplate.header(InternalServiceSecurity.TOKEN_HEADER, token);
            requestTemplate.header(InternalServiceSecurity.SERVICE_HEADER, serviceName);
        };
    }
}
