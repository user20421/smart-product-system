package com.smart.order.infrastructure.messaging;

import com.smart.order.infrastructure.po.OrderEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

@Component
public class OrderExpirationEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderExpirationEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final RabbitAdmin rabbitAdmin;

    public OrderExpirationEventPublisher(RabbitTemplate rabbitTemplate, RabbitAdmin rabbitAdmin) {
        this.rabbitTemplate = rabbitTemplate;
        this.rabbitAdmin = rabbitAdmin;
    }

    public void publish(OrderEntity order) {
        try {
            send(order);
        } catch (AmqpException exception) {
            log.warn("订单 {} 延迟取消消息发送失败，尝试重建消息拓扑", order.getOrderNo());
            try {
                rabbitAdmin.initialize();
                send(order);
            } catch (RuntimeException recoveryException) {
                log.error("订单 {} 延迟取消消息恢复失败，将由数据库扫描兜底", order.getOrderNo(), recoveryException);
            }
        }
    }

    private void send(OrderEntity order) {
        long expiration = Math.max(0, Duration.between(LocalDateTime.now(), order.getExpiresAt()).toMillis());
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
    }
}
