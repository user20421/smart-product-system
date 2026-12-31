package com.smart.order;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.cart.infrastructure.mapper.CartItemMapper;
import com.smart.common.api.CursorPageResponse;
import com.smart.common.exception.BusinessException;
import com.smart.cart.infrastructure.po.CartItemEntity;
import com.smart.common.test.MySqlTestSupport;
import com.smart.common.test.TestResources;
import com.smart.order.controller.request.AfterSaleCreateRequest;
import com.smart.order.controller.request.CreateOrderRequest;
import com.smart.order.controller.request.PayOrderRequest;
import com.smart.order.controller.response.AfterSaleResponse;
import com.smart.order.controller.response.OrderResponse;
import com.smart.order.domain.enums.AfterSaleStatus;
import com.smart.order.infrastructure.mapper.AfterSaleMapper;
import com.smart.order.infrastructure.mapper.RefundRecordMapper;
import com.smart.order.service.AfterSaleService;
import com.smart.order.service.AfterSaleRecoveryService;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.mapper.OrderInventoryRecoveryMapper;
import com.smart.order.infrastructure.mapper.PaymentRecordMapper;
import com.smart.order.infrastructure.po.OrderInventoryRecoveryEntity;
import com.smart.order.service.OrderInventoryRecoveryService;
import com.smart.order.service.OrderPersistenceService;
import com.smart.order.infrastructure.messaging.OrderExpirationListener;
import com.smart.order.infrastructure.po.OrderEntity;
import com.smart.order.service.OrderExpirationService;
import com.smart.order.service.OrderService;
import com.smart.order.service.PaymentService;
import com.smart.order.support.InventoryStubServer;
import com.smart.product.api.ProductClient;
import com.smart.product.api.dto.SkuDTO;
import com.smart.user.api.UserClient;
import com.smart.user.api.dto.AddressDTO;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = OrderServiceApplication.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "order.payment-timeout=PT5S",
        "order.expiration.scan-delay-ms=600000",
        "order.inventory-recovery.scan-delay-ms=600000",
        "order.inventory-recovery.initial-delay-ms=600000",
        "order.after-sale-recovery.scan-delay-ms=600000",
        "order.after-sale-recovery.initial-delay-ms=600000",
        "order.payment-recovery.enabled=false",
        "security.internal.token=integration-internal-token"
})
class OrderWorkflowIntegrationTest extends MySqlTestSupport {

    private static final long SKU_ID = 1001L;
    private static final InventoryStubServer INVENTORY_STUB = new InventoryStubServer();

    @MockitoBean
    private ProductClient productClient;
    @MockitoBean
    private UserClient userClient;
    @MockitoSpyBean
    private OrderPersistenceService orderPersistenceService;

    @Autowired
    private OrderService orderService;
    @Autowired
    private OrderInventoryRecoveryService orderInventoryRecoveryService;
    @Autowired
    private OrderInventoryRecoveryMapper orderInventoryRecoveryMapper;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private OrderExpirationService orderExpirationService;
    @Autowired
    private OrderExpirationListener orderExpirationListener;
    @Autowired
    private AfterSaleService afterSaleService;
    @Autowired
    private AfterSaleRecoveryService afterSaleRecoveryService;
    @Autowired
    private AfterSaleMapper afterSaleMapper;
    @Autowired
    private RefundRecordMapper refundRecordMapper;
    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private PaymentRecordMapper paymentRecordMapper;
    @Autowired
    private CartItemMapper cartItemMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void inventoryProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.rabbitmq.host", () -> TestResources.rabbitMq().host());
        registry.add("spring.rabbitmq.port", () -> TestResources.rabbitMq().port());
        registry.add("spring.rabbitmq.username", () -> TestResources.rabbitMq().username());
        registry.add("spring.rabbitmq.password", () -> TestResources.rabbitMq().password());
        registry.add("spring.rabbitmq.virtual-host", () -> TestResources.rabbitMq().virtualHost());
        registry.add("spring.data.redis.host", () -> TestResources.redis().host());
        registry.add("spring.data.redis.port", () -> TestResources.redis().port());
        registry.add("spring.data.redis.password", () -> TestResources.redis().password());
        registry.add("spring.data.redis.database", () -> TestResources.redis().database());
        registry.add("spring.cloud.openfeign.client.config.inventory-service.url", INVENTORY_STUB::getUrl);
    }

    @BeforeEach
    void setUp() {
        INVENTORY_STUB.reset();
        reset(productClient, userClient);
        when(userClient.getAddress(anyLong(), anyLong())).thenReturn(new AddressDTO(
                "测试收货人", "13900000000", "浙江省", "杭州市", "西湖区", "集成测试地址"
        ));
        when(productClient.getSku(SKU_ID)).thenReturn(new SkuDTO(
                SKU_ID,
                2001L,
                "集成测试商品",
                "ON_SHELF",
                "SKU-INTEGRATION",
                "集成测试商品 默认规格",
                new BigDecimal("99.00"),
                null,
                "ENABLED",
                List.of()
        ));
    }

    @AfterAll
    static void stopInventoryStub() {
        INVENTORY_STUB.close();
    }

    @Test
    void shouldCreateAndPayOrderWithIdempotentRequests() {
        long memberId = 101L;
        addCartItem(memberId, 2);
        OrderResponse created = orderService.create(memberId, new CreateOrderRequest(10L, "CREATE-PAID-ORDER"));

        assertEquals(OrderStatus.PENDING_PAYMENT, created.status());
        assertEquals(new BigDecimal("198.00"), created.totalAmount());
        assertEquals(1, INVENTORY_STUB.reserveCount());
        assertEquals(0, cartItemMapper.selectCount(
                Wrappers.lambdaQuery(CartItemEntity.class).eq(CartItemEntity::getMemberId, memberId)
        ));

        OrderResponse repeated = orderService.create(memberId, new CreateOrderRequest(10L, "CREATE-PAID-ORDER"));
        assertEquals(created.id(), repeated.id());
        assertEquals(1, INVENTORY_STUB.reserveCount());
        assertEquals(1, orderMapper.selectCount(
                Wrappers.lambdaQuery(OrderEntity.class).eq(OrderEntity::getMemberId, memberId)
        ));

        OrderEntity order = orderMapper.selectById(created.id());
        order.setExpiresAt(LocalDateTime.now().plusMinutes(5));
        orderMapper.updateById(order);
        OrderResponse paid = paymentService.pay(memberId, created.id(), new PayOrderRequest("PAY-ORDER-1"));

        assertEquals(OrderStatus.PAID, paid.status());
        assertNotNull(paid.paidAt());
        assertEquals(1, INVENTORY_STUB.deductCount(created.orderNo()));
        assertEquals(1, paymentRecordMapper.selectCount(
                Wrappers.lambdaQuery(com.smart.order.infrastructure.po.PaymentRecordEntity.class)
                        .eq(com.smart.order.infrastructure.po.PaymentRecordEntity::getOrderId, created.id())
        ));

        paymentService.pay(memberId, created.id(), new PayOrderRequest("PAY-ORDER-1"));
        assertEquals(1, INVENTORY_STUB.deductCount(created.orderNo()));
        assertEquals(1, paymentRecordMapper.selectCount(
                Wrappers.lambdaQuery(com.smart.order.infrastructure.po.PaymentRecordEntity.class)
                        .eq(com.smart.order.infrastructure.po.PaymentRecordEntity::getOrderId, created.id())
        ));
    }

    @Test
    void shouldListOrdersWithCursorWithoutDuplicates() {
        long memberId = 108L;
        addCartItem(memberId, 1);
        OrderResponse first = orderService.create(memberId, new CreateOrderRequest(10L, "CREATE-CURSOR-1"));
        addCartItem(memberId, 1);
        OrderResponse second = orderService.create(memberId, new CreateOrderRequest(10L, "CREATE-CURSOR-2"));
        addCartItem(memberId, 1);
        OrderResponse third = orderService.create(memberId, new CreateOrderRequest(10L, "CREATE-CURSOR-3"));

        CursorPageResponse<OrderResponse> firstPage = orderService.listAfter(memberId, 2, null, null);
        CursorPageResponse<OrderResponse> secondPage = orderService.listAfter(memberId, 2, null, firstPage.nextCursor());

        assertEquals(List.of(third.id(), second.id()), firstPage.records().stream().map(OrderResponse::id).toList());
        assertEquals(List.of(first.id()), secondPage.records().stream().map(OrderResponse::id).toList());
        assertEquals(null, secondPage.nextCursor());
        assertThrows(BusinessException.class, () -> orderService.listAfter(109L, 2, null, firstPage.nextCursor()));
        assertThrows(BusinessException.class, () -> orderService.list(memberId, 1001, 10, null));
    }

    @Test
    void shouldShipAndConfirmReceiptIdempotently() {
        long memberId = 104L;
        addCartItem(memberId, 1);
        OrderResponse created = orderService.create(memberId, new CreateOrderRequest(10L, "CREATE-FULFILLMENT-ORDER"));
        assertThrows(BusinessException.class, () -> orderService.ship(created.id()));
        paymentService.pay(memberId, created.id(), new PayOrderRequest("PAY-FULFILLMENT-ORDER"));
        assertThrows(BusinessException.class, () -> orderService.confirmReceipt(memberId, created.id()));

        OrderResponse shipped = orderService.ship(created.id());

        assertEquals(OrderStatus.SHIPPED, shipped.status());
        assertEquals("智能物流", shipped.carrier());
        assertNotNull(shipped.trackingNo());
        assertNotNull(shipped.shippedAt());
        OrderResponse shippedAgain = orderService.ship(created.id());
        assertEquals(shipped.trackingNo(), shippedAgain.trackingNo());
        assertEquals(shipped.version(), shippedAgain.version());
        assertThrows(BusinessException.class, () -> orderService.confirmReceipt(999L, created.id()));

        OrderResponse completed = orderService.confirmReceipt(memberId, created.id());

        assertEquals(OrderStatus.COMPLETED, completed.status());
        assertNotNull(completed.receivedAt());
        assertEquals(completed.version(), orderService.confirmReceipt(memberId, created.id()).version());
    }

    @Test
    void shouldCancelExpiredOrderThroughRabbitMqAndIgnoreDuplicateCancel() {
        long memberId = 102L;
        addCartItem(memberId, 1);
        OrderResponse created = orderService.create(memberId, new CreateOrderRequest(10L, "CREATE-EXPIRED-ORDER"));

        await().atMost(java.time.Duration.ofSeconds(60)).untilAsserted(() -> {
            assertEquals(OrderStatus.CANCELLED, orderMapper.selectById(created.id()).getStatus());
            assertEquals(1, INVENTORY_STUB.releaseCount(created.orderNo()));
        });

        orderService.cancel(memberId, created.id());
        orderExpirationListener.onExpiration(created.orderNo());
        assertEquals(1, INVENTORY_STUB.releaseCount(created.orderNo()));
    }

    @Test
    void shouldCancelExpiredOrderThroughDatabaseFallback() {
        long memberId = 103L;
        OrderEntity order = new OrderEntity();
        order.setOrderNo("ORD-DATABASE-FALLBACK");
        order.setMemberId(memberId);
        order.setRequestNo("DATABASE-FALLBACK");
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setTotalQuantity(1);
        order.setTotalAmount(new BigDecimal("99.00"));
        order.setReceiverName("测试收货人");
        order.setReceiverPhone("13900000000");
        order.setProvince("浙江省");
        order.setCity("杭州市");
        order.setDistrict("西湖区");
        order.setDetail("集成测试地址");
        order.setExpiresAt(LocalDateTime.now().minusSeconds(1));
        order.setVersion(0);
        order.setDeleted(0);
        orderMapper.insert(order);

        orderExpirationService.cancelExpiredOrders();

        assertEquals(OrderStatus.CANCELLED, orderMapper.selectById(order.getId()).getStatus());
        assertEquals(1, INVENTORY_STUB.releaseCount(order.getOrderNo()));
    }

    @Test
    void shouldPersistAndRetryInventoryReleaseWhenOrderCreationFails() {
        long memberId = 110L;
        addCartItem(memberId, 1);
        doThrow(new IllegalStateException("模拟订单保存失败"))
                .when(orderPersistenceService).save(any(), anyList(), anyList());
        INVENTORY_STUB.setFailReleases(true);

        assertThrows(IllegalStateException.class, () -> orderService.create(
                memberId, new CreateOrderRequest(10L, "CREATE-RECOVERY-ORDER")
        ));

        OrderInventoryRecoveryEntity recovery = orderInventoryRecoveryMapper.selectOne(null);
        assertEquals("RETRY", recovery.getStatus());
        assertEquals(1, recovery.getRetryCount());
        assertEquals(1, INVENTORY_STUB.reservationCount(recovery.getOrderNo()));
        assertEquals(0, orderMapper.selectCount(null));

        INVENTORY_STUB.setFailReleases(false);
        jdbcTemplate.update(
                "UPDATE order_inventory_recovery SET next_retry_at = NOW(6) - INTERVAL 1 SECOND WHERE id = ?",
                recovery.getId()
        );
        orderInventoryRecoveryService.recoverPending();

        OrderInventoryRecoveryEntity recovered = orderInventoryRecoveryMapper.selectById(recovery.getId());
        assertEquals("COMPLETED", recovered.getStatus());
        assertEquals(0, INVENTORY_STUB.reservationCount(recovery.getOrderNo()));
        assertEquals(1, INVENTORY_STUB.releaseCount(recovery.getOrderNo()));
        assertEquals(0, orderMapper.selectCount(null));
    }

    @Test
    void shouldRecoverStalePreparationWithoutOrder() {
        String orderNo = "RECOVERY-CRASH";
        INVENTORY_STUB.addReservation(new com.smart.inventory.api.dto.InventoryReserveRequest(
                110L, orderNo, SKU_ID, 1
        ));
        orderInventoryRecoveryService.prepare(orderNo);
        jdbcTemplate.update(
                "UPDATE order_inventory_recovery SET next_retry_at = NOW(6) - INTERVAL 1 SECOND WHERE order_no = ?",
                orderNo
        );

        orderInventoryRecoveryService.recoverPending();

        OrderInventoryRecoveryEntity recovery = orderInventoryRecoveryMapper.selectOne(
                Wrappers.lambdaQuery(OrderInventoryRecoveryEntity.class)
                        .eq(OrderInventoryRecoveryEntity::getOrderNo, orderNo)
        );
        assertEquals("COMPLETED", recovery.getStatus());
        assertEquals(0, INVENTORY_STUB.reservationCount(orderNo));
        assertEquals(1, INVENTORY_STUB.releaseCount(orderNo));
        assertEquals(0, orderMapper.selectCount(null));
    }

    @Test
    void shouldCleanupOnlyExpiredCompletedInventoryRecoveries() {
        orderInventoryRecoveryService.prepare("RECOVERY-OLD-COMPLETED");
        orderInventoryRecoveryService.prepare("RECOVERY-OLD-PENDING");
        jdbcTemplate.update(
                "UPDATE order_inventory_recovery SET status='COMPLETED', updated_at=NOW(6)-INTERVAL 31 DAY, "
                        + "next_retry_at=NOW(6)-INTERVAL 31 DAY WHERE order_no=?",
                "RECOVERY-OLD-COMPLETED"
        );
        jdbcTemplate.update(
                "UPDATE order_inventory_recovery SET status='PENDING', updated_at=NOW(6)-INTERVAL 31 DAY, "
                        + "next_retry_at=NOW(6)+INTERVAL 1 DAY WHERE order_no=?",
                "RECOVERY-OLD-PENDING"
        );

        orderInventoryRecoveryService.cleanupCompleted();

        assertEquals(0, orderInventoryRecoveryMapper.selectCount(
                Wrappers.lambdaQuery(OrderInventoryRecoveryEntity.class)
                        .eq(OrderInventoryRecoveryEntity::getStatus, "COMPLETED")
        ));
        assertEquals(1, orderInventoryRecoveryMapper.selectCount(
                Wrappers.lambdaQuery(OrderInventoryRecoveryEntity.class)
                        .eq(OrderInventoryRecoveryEntity::getStatus, "PENDING")
        ));
    }

    @Test
    void shouldSupportPartialAfterSalesWithIndependentReviews() {
        long memberId = 105L;
        OrderResponse completed = createCompletedOrder(memberId, 3, "PARTIAL-AFTER-SALE");
        Long orderItemId = completed.items().get(0).id();
        AfterSaleCreateRequest firstRequest = new AfterSaleCreateRequest(
                "AS-PART-1", "第一次部分退货",
                java.util.List.of(new AfterSaleCreateRequest.Item(orderItemId, 1))
        );

        AfterSaleResponse first = afterSaleService.apply(memberId, completed.id(), firstRequest);

        assertEquals(AfterSaleStatus.PENDING, first.status());
        assertEquals(new BigDecimal("99.00"), first.refundAmount());
        assertEquals(first.id(), afterSaleService.apply(memberId, completed.id(), firstRequest).id());
        assertThrows(BusinessException.class, () -> afterSaleService.apply(
                memberId,
                completed.id(),
                new AfterSaleCreateRequest("AS-PART-OVER", "超退", java.util.List.of(
                        new AfterSaleCreateRequest.Item(orderItemId, 3)
                ))
        ));
        assertThrows(BusinessException.class, () -> afterSaleService.detailForMember(999L, first.id()));
        assertEquals(2, orderService.detail(memberId, completed.id()).items().get(0).availableAfterSaleQuantity());

        AfterSaleResponse approved = afterSaleService.approve(first.id());

        assertEquals(AfterSaleStatus.COMPLETED, approved.status());
        assertNotNull(approved.completedAt());
        afterSaleService.approve(first.id());
        assertEquals(1, INVENTORY_STUB.restockCount(first.afterSaleNo()));
        assertEquals(1, refundRecordMapper.selectCount(null));
        OrderResponse partial = orderService.detail(memberId, completed.id());
        assertEquals("PARTIAL_REFUNDED", partial.afterSaleStatus());
        assertEquals(1, partial.refundedQuantity());
        assertEquals(new BigDecimal("99.00"), partial.refundAmount());

        AfterSaleResponse rejected = afterSaleService.apply(
                memberId,
                completed.id(),
                new AfterSaleCreateRequest("AS-PART-2", "审核拒绝", java.util.List.of(
                        new AfterSaleCreateRequest.Item(orderItemId, 2)
                ))
        );
        afterSaleService.reject(rejected.id());
        assertEquals(0, INVENTORY_STUB.restockCount(rejected.afterSaleNo()));
        assertEquals(2, orderService.detail(memberId, completed.id()).items().get(0).availableAfterSaleQuantity());

        AfterSaleResponse third = afterSaleService.apply(
                memberId,
                completed.id(),
                new AfterSaleCreateRequest("AS-PART-3", "退完剩余数量", java.util.List.of(
                        new AfterSaleCreateRequest.Item(orderItemId, 2)
                ))
        );
        afterSaleService.approve(third.id());

        OrderResponse refunded = orderService.detail(memberId, completed.id());
        assertEquals("REFUNDED", refunded.afterSaleStatus());
        assertEquals(3, refunded.refundedQuantity());
        assertEquals(new BigDecimal("297.00"), refunded.refundAmount());
        assertEquals(0, refunded.items().get(0).availableAfterSaleQuantity());
        assertEquals(3, INVENTORY_STUB.restockQuantity(completed.orderNo()));
        assertEquals(2, refundRecordMapper.selectCount(null));
        assertThrows(BusinessException.class, () -> afterSaleService.apply(
                memberId,
                completed.id(),
                new AfterSaleCreateRequest("AS-PART-EMPTY", "已全部退完", java.util.List.of(
                        new AfterSaleCreateRequest.Item(orderItemId, 1)
                ))
        ));
    }

    @Test
    void shouldRefundWholeOrderInOneReview() {
        long memberId = 106L;
        OrderResponse completed = createCompletedOrder(memberId, 2, "FULL-AFTER-SALE");
        Long orderItemId = completed.items().get(0).id();

        AfterSaleResponse afterSale = afterSaleService.apply(
                memberId,
                completed.id(),
                new AfterSaleCreateRequest("AS-FULL", "整单退货", java.util.List.of(
                        new AfterSaleCreateRequest.Item(orderItemId, 2)
                ))
        );
        afterSaleService.approve(afterSale.id());

        OrderResponse refunded = orderService.detail(memberId, completed.id());
        assertEquals("REFUNDED", refunded.afterSaleStatus());
        assertEquals(new BigDecimal("198.00"), refunded.refundAmount());
        assertEquals(2, refunded.refundedQuantity());
        assertEquals(1, afterSaleService.listForAdmin(1, 10, null, null).total());
        assertEquals(1, afterSaleService.listForMember(memberId, completed.id()).size());
        assertEquals(1, refundRecordMapper.selectCount(null));
        assertThrows(BusinessException.class, () -> afterSaleService.reject(afterSale.id()));
    }

    @Test
    void shouldRecoverApprovedAfterSaleAfterRestockFailure() {
        long memberId = 111L;
        OrderResponse completed = createCompletedOrder(memberId, 1, "RECOVERY-AFTER-SALE");
        Long orderItemId = completed.items().get(0).id();
        AfterSaleResponse afterSale = afterSaleService.apply(
                memberId,
                completed.id(),
                new AfterSaleCreateRequest("AS-RECOVERY", "恢复验证", java.util.List.of(
                        new AfterSaleCreateRequest.Item(orderItemId, 1)
                ))
        );
        INVENTORY_STUB.setFailRestocks(true);

        assertThrows(BusinessException.class, () -> afterSaleService.approve(afterSale.id()));
        assertEquals(AfterSaleStatus.APPROVED, afterSaleMapper.selectById(afterSale.id()).getStatus());
        assertEquals(0, refundRecordMapper.selectCount(null));

        INVENTORY_STUB.setFailRestocks(false);
        jdbcTemplate.update(
                "UPDATE after_sale SET updated_at = NOW(6) - INTERVAL 2 MINUTE WHERE id = ?",
                afterSale.id()
        );
        afterSaleRecoveryService.recoverApprovedAfterSales();

        assertEquals(AfterSaleStatus.COMPLETED, afterSaleMapper.selectById(afterSale.id()).getStatus());
        assertEquals(1, INVENTORY_STUB.restockCount(afterSale.afterSaleNo()));
        assertEquals(1, refundRecordMapper.selectCount(null));
    }

    @Test
    void shouldPreventConcurrentAfterSaleQuantityExceeded() throws Exception {
        long memberId = 107L;
        OrderResponse completed = createCompletedOrder(memberId, 2, "CONCURRENT-AFTER-SALE");
        Long orderItemId = completed.items().get(0).id();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        try {
            List<Future<Void>> results = executor.invokeAll(List.of(
                    () -> {
                        start.countDown();
                        start.await();
                        applyConcurrently(memberId, completed.id(), orderItemId, "AS-CONCURRENT-1", successes, conflicts);
                        return null;
                    },
                    () -> {
                        start.countDown();
                        start.await();
                        applyConcurrently(memberId, completed.id(), orderItemId, "AS-CONCURRENT-2", successes, conflicts);
                        return null;
                    }
            ));
            for (Future<Void> result : results) {
                result.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, successes.get());
        assertEquals(1, conflicts.get());
        assertEquals(1, afterSaleMapper.selectCount(null));
    }

    private void applyConcurrently(
            long memberId,
            long orderId,
            long orderItemId,
            String requestNo,
            AtomicInteger successes,
            AtomicInteger conflicts
    ) {
        try {
            afterSaleService.apply(
                    memberId,
                    orderId,
                    new AfterSaleCreateRequest(requestNo, "并发售后", List.of(
                            new AfterSaleCreateRequest.Item(orderItemId, 2)
                    ))
            );
            successes.incrementAndGet();
        } catch (BusinessException exception) {
            if (!"AFTER_SALE_QUANTITY_EXCEEDED".equals(exception.getCode())) {
                throw exception;
            }
            conflicts.incrementAndGet();
        }
    }

    private OrderResponse createCompletedOrder(long memberId, int quantity, String requestPrefix) {
        addCartItem(memberId, quantity);
        OrderResponse created = orderService.create(
                memberId, new CreateOrderRequest(10L, "CREATE-" + requestPrefix)
        );
        paymentService.pay(memberId, created.id(), new PayOrderRequest("PAY-" + requestPrefix));
        orderService.ship(created.id());
        orderService.confirmReceipt(memberId, created.id());
        return orderService.detail(memberId, created.id());
    }

    @AfterEach
    void cleanTestData() {
        jdbcTemplate.update("DELETE FROM refund_record");
        jdbcTemplate.update("DELETE FROM after_sale_item");
        jdbcTemplate.update("DELETE FROM after_sale");
        jdbcTemplate.update("DELETE FROM payment_record");
        jdbcTemplate.update("DELETE FROM order_item");
        jdbcTemplate.update("DELETE FROM order_inventory_recovery");
        jdbcTemplate.update("DELETE FROM order_info");
        jdbcTemplate.update("DELETE FROM cart_item");
        INVENTORY_STUB.reset();
    }

    private void addCartItem(long memberId, int quantity) {
        CartItemEntity cartItem = new CartItemEntity();
        cartItem.setMemberId(memberId);
        cartItem.setSkuId(SKU_ID);
        cartItem.setSkuName("集成测试商品 默认规格");
        cartItem.setSkuPrice(new BigDecimal("99.00"));
        cartItem.setQuantity(quantity);
        cartItem.setSelected(true);
        cartItem.setVersion(0);
        cartItemMapper.insert(cartItem);
    }
}
