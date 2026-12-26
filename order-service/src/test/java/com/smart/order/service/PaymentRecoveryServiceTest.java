package com.smart.order.service;

import com.smart.order.controller.request.PayOrderRequest;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PaymentRecoveryServiceTest {

    @Test
    void shouldRecoverStalePayingOrderWithStableRequestNumber() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        PaymentService paymentService = mock(PaymentService.class);
        PaymentRecoveryService recoveryService = new PaymentRecoveryService(
                orderMapper,
                paymentService,
                Duration.ofSeconds(1),
                100
        );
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
    }

    @Test
    void shouldIgnoreBatchWithoutStalePayments() {
        OrderMapper orderMapper = mock(OrderMapper.class);
        PaymentService paymentService = mock(PaymentService.class);
        PaymentRecoveryService recoveryService = new PaymentRecoveryService(
                orderMapper,
                paymentService,
                Duration.ofSeconds(1),
                100
        );
        when(orderMapper.selectList(any())).thenReturn(List.of());

        recoveryService.recoverStalePayments();

        verifyNoInteractions(paymentService);
    }
}
