package com.smart.order.service;

import com.smart.order.controller.request.PayOrderRequest;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PaymentRecoveryServiceTest {

    private OrderMapper orderMapper;
    private PaymentService paymentService;
    private RLock lock;
    private PaymentRecoveryService recoveryService;

    @BeforeEach
    void setUp() throws InterruptedException {
        orderMapper = mock(OrderMapper.class);
        paymentService = mock(PaymentService.class);
        RedissonClient redissonClient = mock(RedissonClient.class);
        lock = mock(RLock.class);
        when(redissonClient.getLock("order:payment-recovery:lock")).thenReturn(lock);
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        recoveryService = new PaymentRecoveryService(
                orderMapper,
                paymentService,
                redissonClient,
                Duration.ofSeconds(1),
                100
        );
    }

    @Test
    void shouldRecoverStalePayingOrderWithStableRequestNumber() {
        OrderEntity order = new OrderEntity();
        order.setId(1L);
        order.setMemberId(2L);
        order.setOrderNo("ORD-1");
        order.setStatus(OrderStatus.PAYING);
        when(orderMapper.selectList(any())).thenReturn(List.of(order));

        recoveryService.recoverStalePayments();

        ArgumentCaptor<PayOrderRequest> captor = ArgumentCaptor.forClass(PayOrderRequest.class);
        verify(paymentService).pay(eq(2L), eq(1L), captor.capture());
        assertEquals("RECOVERY:ORD-1", captor.getValue().requestNo());
        verify(lock).unlock();
    }

    @Test
    void shouldIgnoreBatchWithoutStalePayments() {
        when(orderMapper.selectList(any())).thenReturn(List.of());

        recoveryService.recoverStalePayments();

        verifyNoInteractions(paymentService);
        verify(lock).unlock();
    }

    @Test
    void shouldSkipWhenAnotherInstanceHoldsLock() throws InterruptedException {
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(false);

        recoveryService.recoverStalePayments();

        verifyNoInteractions(orderMapper, paymentService);
    }

    @Test
    void shouldKeepRecoveredPaymentWhenUnlockFails() {
        OrderEntity order = new OrderEntity();
        order.setId(1L);
        order.setMemberId(2L);
        order.setOrderNo("ORD-1");
        order.setStatus(OrderStatus.PAYING);
        when(orderMapper.selectList(any())).thenReturn(List.of(order));
        when(lock.isHeldByCurrentThread())
                .thenThrow(new org.springframework.data.redis.RedisConnectionFailureException("Redis unavailable"));

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> recoveryService.recoverStalePayments());

        verify(paymentService).pay(eq(2L), eq(1L), eq(new PayOrderRequest("RECOVERY:ORD-1")));
    }
}
