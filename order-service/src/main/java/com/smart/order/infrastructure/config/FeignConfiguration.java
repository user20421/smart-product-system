package com.smart.order.infrastructure.config;

import feign.Retryer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FeignConfiguration {

    @Bean
    public Retryer feignRetryer() {
        return new Retryer.Default(100, 500, 2);
    }
}
