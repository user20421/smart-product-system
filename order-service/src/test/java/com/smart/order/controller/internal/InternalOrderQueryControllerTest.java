package com.smart.order.controller.internal;

import com.smart.common.api.PageResponse;
import com.smart.order.controller.response.OrderResponse;
import com.smart.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InternalOrderQueryControllerTest {

    @Mock
    private OrderService orderService;

    @Test
    void shouldQueryOnlyCurrentMemberOrders() {
        InternalOrderQueryController controller = new InternalOrderQueryController(orderService);
        PageResponse<OrderResponse> page = new PageResponse<>(List.of(), 0, 1, 5, 0);
        when(orderService.list(1001L, 1, 5, null)).thenReturn(page);

        assertSame(page, controller.recent(1001L, 5).data());
        verify(orderService).list(1001L, 1, 5, null);
    }

    @Test
    void shouldQueryOnlyCurrentMemberOrderDetail() {
        InternalOrderQueryController controller = new InternalOrderQueryController(orderService);
        OrderResponse order = mock(OrderResponse.class);
        when(orderService.detail(1001L, 123456L)).thenReturn(order);

        assertSame(order, controller.detail(1001L, 123456L).data());
        verify(orderService).detail(1001L, 123456L);
    }
}
