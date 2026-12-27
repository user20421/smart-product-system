package com.smart.promotion.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class PromotionConfiguration {

    @Bean
    public Clock promotionClock() {
        return Clock.systemDefaultZone();
    }
}
