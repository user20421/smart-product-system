package com.smart.order.infrastructure.messaging;

import com.smart.order.infrastructure.po.OrderEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

@Component
public class OrderExpirationEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderExpirationEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public OrderExpirationEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publish(OrderEntity order) {
        long expiration = Math.max(0, Duration.between(LocalDateTime.now(), order.getExpiresAt()).toMillis());
        try {
            rabbitTemplate.convertAndSend(
                    OrderExpirationMessagingConfiguration.DELAY_EXCHANGE,
                    OrderExpirationMessagingConfiguration.DELAY_ROUTING_KEY,
                    order.getOrderNo(),
                    message -> {
                        message.getMessageProperties().setMessageId(order.getOrderNo());
                        message.getMessageProperties().setExpiration(Long.toString(expiration));
                        return message;
                    }
            );
        } catch (AmqpException exception) {
            log.error("订单 {} 延迟取消消息发送失败，将由数据库扫描兜底", order.getOrderNo(), exception);
        }
    }
}
