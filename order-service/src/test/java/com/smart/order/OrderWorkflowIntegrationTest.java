package com.smart.order;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.cart.infrastructure.mapper.CartItemMapper;
import com.smart.cart.infrastructure.po.CartItemEntity;
import com.smart.common.test.MySqlContainerSupport;
import com.smart.order.controller.request.CreateOrderRequest;
import com.smart.order.controller.request.PayOrderRequest;
import com.smart.order.controller.response.OrderResponse;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.mapper.PaymentRecordMapper;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = OrderServiceApplication.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "order.payment-timeout=PT5S",
        "order.expiration.scan-delay-ms=600000",
        "order.payment-recovery.enabled=false",
        "security.internal.token=integration-internal-token"
})
class OrderWorkflowIntegrationTest extends MySqlContainerSupport {

    private static final long SKU_ID = 1001L;
    private static final InventoryStubServer INVENTORY_STUB = new InventoryStubServer();

    @Container
    private static final RabbitMQContainer RABBITMQ = new RabbitMQContainer(
            DockerImageName.parse("rabbitmq:4.1.8-management")
    ).withLabel("com.smart.test-resource", "integration");

    @MockitoBean
    private ProductClient productClient;
    @MockitoBean
    private UserClient userClient;

    @Autowired
    private OrderService orderService;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private OrderExpirationService orderExpirationService;
    @Autowired
    private OrderExpirationListener orderExpirationListener;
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
        registry.add("spring.rabbitmq.host", RABBITMQ::getHost);
        registry.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
        registry.add("spring.rabbitmq.username", () -> "guest");
        registry.add("spring.rabbitmq.password", () -> "guest");
        registry.add("spring.rabbitmq.virtual-host", () -> "/");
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
    void shouldCancelExpiredOrderThroughRabbitMqAndIgnoreDuplicateCancel() {
        long memberId = 102L;
        addCartItem(memberId, 1);
        OrderResponse created = orderService.create(memberId, new CreateOrderRequest(10L, "CREATE-EXPIRED-ORDER"));

        await().atMost(java.time.Duration.ofSeconds(20)).untilAsserted(() -> {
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

    @AfterEach
    void cleanTestData() {
        jdbcTemplate.update("DELETE FROM payment_record");
        jdbcTemplate.update("DELETE FROM order_item");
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
