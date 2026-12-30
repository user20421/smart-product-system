package com.smart.order.service;

import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrderExpirationServiceTest {

    private OrderMapper orderMapper;
    private OrderCancellationService orderCancellationService;
    private RLock lock;
    private OrderExpirationService expirationService;

    @BeforeEach
    void setUp() throws InterruptedException {
        orderMapper = mock(OrderMapper.class);
        orderCancellationService = mock(OrderCancellationService.class);
        RedissonClient redissonClient = mock(RedissonClient.class);
        lock = mock(RLock.class);
        when(redissonClient.getLock("order:expiration:lock")).thenReturn(lock);
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        expirationService = new OrderExpirationService(
                orderMapper,
                orderCancellationService,
                redissonClient,
                100
        );
    }

    @Test
    void shouldCancelExpiredOrderAndReleaseLock() {
        OrderEntity order = new OrderEntity();
        order.setId(1L);
        when(orderMapper.selectList(any())).thenReturn(List.of(order));

        expirationService.cancelExpiredOrders();

        verify(orderCancellationService).cancelExpired(1L);
        verify(lock).unlock();
    }

    @Test
    void shouldSkipWhenAnotherInstanceHoldsLock() throws InterruptedException {
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(false);

        expirationService.cancelExpiredOrders();

        verifyNoInteractions(orderMapper, orderCancellationService);
    }
}
