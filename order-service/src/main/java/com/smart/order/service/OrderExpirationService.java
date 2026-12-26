package com.smart.order.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@ConditionalOnProperty(prefix = "order.expiration", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OrderExpirationService {

    private static final Logger log = LoggerFactory.getLogger(OrderExpirationService.class);

    private final OrderMapper orderMapper;
    private final OrderCancellationService orderCancellationService;
    private final int batchSize;

    public OrderExpirationService(
            OrderMapper orderMapper,
            OrderCancellationService orderCancellationService,
            @Value("${order.expiration.batch-size:100}") int batchSize
    ) {
        this.orderMapper = orderMapper;
        this.orderCancellationService = orderCancellationService;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${order.expiration.scan-delay-ms:60000}")
    public void cancelExpiredOrders() {
        LocalDateTime now = LocalDateTime.now();
        List<OrderEntity> expiredOrders = orderMapper.selectList(
                Wrappers.lambdaQuery(OrderEntity.class)
                        .and(wrapper -> wrapper
                                .eq(OrderEntity::getStatus, OrderStatus.PENDING_PAYMENT)
                                .le(OrderEntity::getExpiresAt, now)
                                .or()
                                .eq(OrderEntity::getStatus, OrderStatus.CANCELLING)
                                .le(OrderEntity::getUpdatedAt, now.minusMinutes(1)))
                        .orderByAsc(OrderEntity::getExpiresAt)
                        .last("LIMIT " + batchSize)
        );
        for (OrderEntity order : expiredOrders) {
            try {
                orderCancellationService.cancelExpired(order.getId());
            } catch (RuntimeException exception) {
                log.warn("超时订单 {} 自动取消失败，将在下次扫描时重试", order.getOrderNo(), exception);
            }
        }
    }
}
