package com.smart.product.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "search.backend", havingValue = "elasticsearch")
public class ProductRabbitConfig {

    public static final String EXCHANGE = "product.events.exchange";
    public static final String QUEUE = "product.search.queue";
    public static final String ROUTING_KEY = "product.upsert";

    @Bean
    public TopicExchange productEventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue productSearchQueue() {
        return new Queue(QUEUE, true);
    }

    @Bean
    public Binding productSearchBinding(Queue productSearchQueue, TopicExchange productEventsExchange) {
        return BindingBuilder.bind(productSearchQueue).to(productEventsExchange).with(ROUTING_KEY);
    }
}
