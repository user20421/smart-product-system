package com.smart.product.config;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ProductRabbitConfig {

    public static final String EXCHANGE = "product.events.exchange";
    public static final String ROUTING_KEY = "product.upsert";

    @Bean
    public TopicExchange productEventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }
}
