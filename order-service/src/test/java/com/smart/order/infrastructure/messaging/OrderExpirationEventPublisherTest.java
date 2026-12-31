package com.smart.order.infrastructure.messaging;

import com.smart.order.infrastructure.po.OrderEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class OrderExpirationEventPublisherTest {

    private RabbitTemplate rabbitTemplate;
    private RabbitAdmin rabbitAdmin;
    private OrderExpirationEventPublisher publisher;

    @BeforeEach
    void setUp() {
        rabbitTemplate = mock(RabbitTemplate.class);
        rabbitAdmin = mock(RabbitAdmin.class);
        publisher = new OrderExpirationEventPublisher(rabbitTemplate, rabbitAdmin);
    }

    @Test
    void shouldRedeclareTopologyAndRetryAfterPublishFailure() {
        doThrow(new AmqpException("Broker unavailable"))
                .doAnswer(invocation -> {
                    CorrelationData data = invocation.getArgument(4);
                    data.getFuture().complete(new CorrelationData.Confirm(true, null));
                    return null;
                })
                .when(rabbitTemplate).convertAndSend(
                        anyString(), anyString(), any(), any(MessagePostProcessor.class), any(CorrelationData.class)
                );

        publisher.publish(order());

        verify(rabbitAdmin).initialize();
        verify(rabbitTemplate).setMandatory(true);
        verify(rabbitTemplate, times(2)).convertAndSend(
                anyString(), anyString(), any(), any(MessagePostProcessor.class), any(CorrelationData.class)
        );
    }

    @Test
    void shouldLeaveRecoveryToDatabaseWhenRetryAlsoFails() {
        doThrow(new AmqpException("Broker unavailable"))
                .when(rabbitTemplate).convertAndSend(
                        anyString(), anyString(), any(), any(MessagePostProcessor.class), any(CorrelationData.class)
                );

        assertDoesNotThrow(() -> publisher.publish(order()));

        verify(rabbitAdmin).initialize();
        verify(rabbitTemplate, times(2)).convertAndSend(
                anyString(), anyString(), any(), any(MessagePostProcessor.class), any(CorrelationData.class)
        );
    }

    @Test
    void shouldRetryWhenBrokerRejectsMessage() {
        doAnswer(invocation -> {
            CorrelationData data = invocation.getArgument(4);
            data.getFuture().complete(new CorrelationData.Confirm(false, "rejected"));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                anyString(), anyString(), any(), any(MessagePostProcessor.class), any(CorrelationData.class)
        );

        assertDoesNotThrow(() -> publisher.publish(order()));

        verify(rabbitAdmin).initialize();
        verify(rabbitTemplate, times(2)).convertAndSend(
                anyString(), anyString(), any(), any(MessagePostProcessor.class), any(CorrelationData.class)
        );
    }

    private OrderEntity order() {
        OrderEntity order = new OrderEntity();
        order.setOrderNo("ORD-MQ-FAILURE");
        order.setExpiresAt(LocalDateTime.now().plusMinutes(15));
        return order;
    }
}
