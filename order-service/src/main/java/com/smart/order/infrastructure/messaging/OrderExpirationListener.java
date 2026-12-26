package com.smart.order.infrastructure.messaging;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import com.smart.order.service.OrderCancellationService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class OrderExpirationListener {

    private final OrderMapper orderMapper;
    private final OrderCancellationService orderCancellationService;

    public OrderExpirationListener(OrderMapper orderMapper, OrderCancellationService orderCancellationService) {
        this.orderMapper = orderMapper;
        this.orderCancellationService = orderCancellationService;
    }

    @RabbitListener(queues = OrderExpirationMessagingConfiguration.CANCEL_QUEUE)
    public void onExpiration(String orderNo) {
        OrderEntity order = orderMapper.selectOne(
                Wrappers.lambdaQuery(OrderEntity.class).eq(OrderEntity::getOrderNo, orderNo)
        );
        if (order != null) {
            orderCancellationService.cancelExpired(order.getId());
        }
    }
}
