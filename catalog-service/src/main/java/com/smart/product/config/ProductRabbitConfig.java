package com.smart.product.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "search.backend", havingValue = "elasticsearch")
public class ProductRabbitConfig {

    public static final String EXCHANGE = "product.events.exchange";
    public static final String QUEUE = "product.search.queue";
    public static final String ROUTING_KEY = "product.upsert";
    public static final String DEAD_LETTER_EXCHANGE = "product.search.dead-letter.exchange";
    public static final String DEAD_LETTER_QUEUE = "product.search.dead-letter.queue";
    public static final String DEAD_LETTER_ROUTING_KEY = "product.search.dead-letter";

    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        return new RabbitAdmin(connectionFactory);
    }

    @Bean
    public TopicExchange productEventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue productSearchQueue() {
        return QueueBuilder.durable(QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(DEAD_LETTER_ROUTING_KEY)
                .build();
    }

    @Bean
    public Binding productSearchBinding(Queue productSearchQueue, TopicExchange productEventsExchange) {
        return BindingBuilder.bind(productSearchQueue).to(productEventsExchange).with(ROUTING_KEY);
    }

    @Bean
    public DirectExchange productSearchDeadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    public Queue productSearchDeadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    public Binding productSearchDeadLetterBinding() {
        return BindingBuilder.bind(productSearchDeadLetterQueue())
                .to(productSearchDeadLetterExchange())
                .with(DEAD_LETTER_ROUTING_KEY);
    }
}
