package com.smart.order.infrastructure.messaging;

import com.smart.order.infrastructure.po.OrderEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

@Component
public class OrderExpirationEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderExpirationEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final RabbitAdmin rabbitAdmin;

    public OrderExpirationEventPublisher(RabbitTemplate rabbitTemplate, RabbitAdmin rabbitAdmin) {
        this.rabbitTemplate = rabbitTemplate;
        this.rabbitAdmin = rabbitAdmin;
        this.rabbitTemplate.setMandatory(true);
        this.rabbitTemplate.setReturnsCallback(returned -> log.warn(
                "订单延迟取消消息路由返回，routingKey={}, replyCode={}",
                returned.getRoutingKey(), returned.getReplyCode()
        ));
    }

    public void publish(OrderEntity order) {
        try {
            send(order);
        } catch (Exception exception) {
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("订单 {} 延迟取消消息发送失败，尝试重建消息拓扑", order.getOrderNo());
            try {
                rabbitAdmin.initialize();
                send(order);
            } catch (Exception recoveryException) {
                if (recoveryException instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                log.error("订单 {} 延迟取消消息恢复失败，将由数据库扫描兜底", order.getOrderNo(), recoveryException);
            }
        }
    }

    private void send(OrderEntity order) throws Exception {
        long expiration = Math.max(0, Duration.between(LocalDateTime.now(), order.getExpiresAt()).toMillis());
        CorrelationData correlationData = new CorrelationData(order.getOrderNo());
        rabbitTemplate.convertAndSend(
                OrderExpirationMessagingConfiguration.DELAY_EXCHANGE,
                OrderExpirationMessagingConfiguration.DELAY_ROUTING_KEY,
                order.getOrderNo(),
                message -> {
                    message.getMessageProperties().setMessageId(order.getOrderNo());
                    message.getMessageProperties().setExpiration(Long.toString(expiration));
                    return message;
                },
                correlationData
        );
        CorrelationData.Confirm confirm = correlationData.getFuture().get(5, TimeUnit.SECONDS);
        if (correlationData.getReturned() != null) {
            throw new IllegalStateException("订单延迟取消消息无法路由到取消队列");
        }
        if (!confirm.isAck()) {
            throw new IllegalStateException("Broker未确认订单延迟取消消息：" + confirm.getReason());
        }
    }
}
