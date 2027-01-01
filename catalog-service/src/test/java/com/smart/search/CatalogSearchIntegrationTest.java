package com.smart.search;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.catalog.CatalogServiceApplication;
import com.smart.common.api.CursorPageResponse;
import com.smart.common.test.MySqlTestSupport;
import com.smart.common.test.RedisTestResource;
import com.smart.common.test.TestResources;
import com.smart.product.controller.admin.request.ProductCreateRequest;
import com.smart.product.controller.admin.response.ProductResponse;
import com.smart.product.domain.enums.BrandStatus;
import com.smart.product.domain.enums.CategoryStatus;
import com.smart.product.domain.enums.SkuStatus;
import com.smart.product.infrastructure.mapper.BrandMapper;
import com.smart.product.infrastructure.mapper.CategoryMapper;
import com.smart.product.infrastructure.mapper.ProductSkuMapper;
import com.smart.product.infrastructure.po.BrandEntity;
import com.smart.product.infrastructure.po.CategoryEntity;
import com.smart.product.infrastructure.po.ProductSkuEntity;
import com.smart.product.service.ObjectStorageService;
import com.smart.product.service.ProductOutboxPublisher;
import com.smart.product.service.ProductService;
import com.smart.product.config.ProductRabbitConfig;
import com.smart.search.infrastructure.elasticsearch.ProductSearchRepository;
import com.smart.search.infrastructure.messaging.ProductEventMessage;
import com.smart.search.infrastructure.messaging.ProductSearchListener;
import com.smart.search.service.ElasticsearchProductSearchService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

@SpringBootTest(classes = CatalogServiceApplication.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "search.backend=elasticsearch",
        "spring.rabbitmq.listener.simple.retry.enabled=true",
        "spring.rabbitmq.listener.simple.retry.max-attempts=2",
        "spring.rabbitmq.listener.simple.retry.initial-interval=200ms",
        "spring.rabbitmq.listener.simple.retry.multiplier=1.1",
        "spring.rabbitmq.listener.simple.retry.max-interval=300ms"
})
class CatalogSearchIntegrationTest extends MySqlTestSupport {

    private static RedisTestResource redis;

    @BeforeAll
    static void setUpResources() {
        assumeTrue(
                TestResources.elasticsearchEnabled(),
                "Set SEARCH_BACKEND=elasticsearch and start the shared ES container, or use TEST_RESOURCE_MODE=testcontainers"
        );
        redis = TestResources.redis();
    }

    @MockitoBean
    private ObjectStorageService objectStorageService;
    @MockitoSpyBean
    private ElasticsearchProductSearchService productSearchService;

    @Autowired
    private ProductService productService;
    @Autowired
    private ProductOutboxPublisher productOutboxPublisher;
    @Autowired
    private ProductSearchListener productSearchListener;
    @Autowired
    private ProductSearchRepository productSearchRepository;
    @Autowired
    private CategoryMapper categoryMapper;
    @Autowired
    private BrandMapper brandMapper;
    @Autowired
    private ProductSkuMapper productSkuMapper;
    @Autowired
    private RabbitTemplate rabbitTemplate;
    @Autowired
    private StringRedisTemplate redisTemplate;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void messagingProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.rabbitmq.host", () -> TestResources.rabbitMq().host());
        registry.add("spring.rabbitmq.port", () -> TestResources.rabbitMq().port());
        registry.add("spring.rabbitmq.username", () -> TestResources.rabbitMq().username());
        registry.add("spring.rabbitmq.password", () -> TestResources.rabbitMq().password());
        registry.add("spring.rabbitmq.virtual-host", () -> TestResources.rabbitMq().virtualHost());
        registry.add("spring.data.redis.host", () -> TestResources.redis().host());
        registry.add("spring.data.redis.port", () -> TestResources.redis().port());
        registry.add("spring.data.redis.password", () -> TestResources.redis().password());
        registry.add("spring.data.redis.database", () -> TestResources.redis().database());
        registry.add("spring.elasticsearch.uris", () -> TestResources.elasticsearch().uri());
        registry.add("search.index-name", () -> TestResources.elasticsearch().indexName());
        registry.add("search.consumption-key-prefix", () -> TestResources.redis().keyPrefix() + "search:consumed:");
    }

    @Test
    void shouldSynchronizeOnAndOffShelfThroughRabbitMq() {
        ProductResponse product = createProductWithSku("搜索链路集成测试商品");
        ProductResponse onShelf = productService.onShelf(product.id(), product.version());

        productOutboxPublisher.publishPending();

        await().atMost(java.time.Duration.ofSeconds(30)).untilAsserted(() -> {
            assertTrue(productSearchRepository.findById(product.id()).isPresent());
            assertEquals(1, productSearchService.search(
                    1, 10, product.spuNo(), null, null, null, null, null, null
            ).total());
        });

        ProductResponse offShelf = productService.offShelf(product.id(), onShelf.version());
        assertTrue(offShelf.updatedAt().isAfter(onShelf.updatedAt()));
        productOutboxPublisher.publishPending();

        await().atMost(java.time.Duration.ofSeconds(30)).untilAsserted(() -> {
            assertTrue(productSearchRepository.findById(product.id()).isEmpty());
            assertEquals(0, productSearchService.search(
                    1, 10, product.spuNo(), null, null, null, null, null, null
            ).total());
        });

        ProductResponse restored = productService.onShelf(product.id(), offShelf.version());
        assertTrue(restored.updatedAt().isAfter(offShelf.updatedAt()));
        productOutboxPublisher.publishPending();
        await().atMost(java.time.Duration.ofSeconds(30)).untilAsserted(() -> {
            assertTrue(productSearchRepository.findById(product.id()).isPresent());
            assertEquals(1, productSearchService.search(
                    1, 10, product.spuNo(), null, null, null, null, null, null
            ).total());
        });
    }

    @Test
    void shouldIgnoreDuplicateAndStaleEvents() throws Exception {
        long productId = System.currentTimeMillis();
        Instant now = Instant.now();
        ProductEventMessage latest = event(productId, "最新商品", "ON_SHELF", now, "event-latest");
        String payload = objectMapper.writeValueAsString(latest);
        productSearchListener.onProductEvent(payload);
        assertEquals("最新商品", productSearchRepository.findById(productId).orElseThrow().getName());
        assertTrue(redisTemplate.hasKey(redis.key("search:consumed:event-latest")));

        clearInvocations(productSearchService);
        productSearchListener.onProductEvent(payload);
        verify(productSearchService, never()).upsert(any());
        verify(productSearchService, never()).delete(any(), any());

        ProductEventMessage oldUpdate = event(productId, "旧商品", "ON_SHELF", now.minusSeconds(3600), "event-old-update");
        assertDoesNotThrow(() -> productSearchListener.onProductEvent(objectMapper.writeValueAsString(oldUpdate)));
        assertEquals("最新商品", productSearchRepository.findById(productId).orElseThrow().getName());

        ProductEventMessage oldDelete = event(productId, "旧商品", "OFF_SHELF", now.minusSeconds(3600), "event-old-delete");
        productSearchListener.onProductEvent(objectMapper.writeValueAsString(oldDelete));
        assertEquals("最新商品", productSearchRepository.findById(productId).orElseThrow().getName());
    }

    @Test
    void shouldIgnoreOlderEventWithinSameMillisecond() throws Exception {
        long productId = System.currentTimeMillis() + 3;
        Instant latestTime = Instant.ofEpochSecond(Instant.now().getEpochSecond(), 123456789);
        Instant olderTime = latestTime.minusNanos(1000);
        assertEquals(latestTime.toEpochMilli(), olderTime.toEpochMilli());
        ProductEventMessage latest = event(productId, "同毫秒最新商品", "ON_SHELF", latestTime, "event-latest-micros");
        ProductEventMessage older = event(productId, "同毫秒旧商品", "ON_SHELF", olderTime, "event-old-micros");

        productSearchListener.onProductEvent(objectMapper.writeValueAsString(latest));
        productSearchListener.onProductEvent(objectMapper.writeValueAsString(older));

        assertEquals("同毫秒最新商品", productSearchRepository.findById(productId).orElseThrow().getName());
    }

    @Test
    void shouldTraverseSearchAfterWithoutDuplicates() {
        for (int index = 1; index <= 3; index++) {
            ProductResponse product = createProductWithSku("ES 游标商品 " + index);
            productService.onShelf(product.id(), product.version());
        }
        productOutboxPublisher.publishPending();
        await().atMost(java.time.Duration.ofSeconds(30)).untilAsserted(() ->
                assertEquals(3, productSearchService.search(
                        1, 10, "ES 游标商品", null, null, null, null, null, null
                ).total())
        );

        CursorPageResponse<com.smart.search.controller.response.ProductSearchResponse> firstPage =
                productSearchService.searchAfter(2, null, "ES 游标商品", null, null, null, null, null, null);
        CursorPageResponse<com.smart.search.controller.response.ProductSearchResponse> secondPage =
                productSearchService.searchAfter(2, firstPage.nextCursor(), "ES 游标商品", null, null, null, null, null, null);

        List<Long> ids = new ArrayList<>();
        firstPage.records().forEach(record -> ids.add(record.id()));
        secondPage.records().forEach(record -> ids.add(record.id()));
        assertEquals(2, firstPage.records().size());
        assertEquals(1, secondPage.records().size());
        assertEquals(3, ids.stream().distinct().count());
        assertFalse(secondPage.hasMore());
    }

    @Test
    void shouldRetryWhenSearchTemporarilyFails() throws Exception {
        long productId = System.currentTimeMillis() + 1;
        ProductEventMessage event = event(productId, "失败重试商品", "ON_SHELF", Instant.now(), "event-retry");
        doThrow(new IllegalStateException("Simulated Elasticsearch outage"))
                .doCallRealMethod()
                .when(productSearchService)
                .upsert(any());
        try {
            rabbitTemplate.convertAndSend("product.events.exchange", "product.upsert", objectMapper.writeValueAsString(event));

            await().atMost(java.time.Duration.ofSeconds(20)).untilAsserted(() ->
                    assertTrue(productSearchRepository.findById(productId).isPresent())
            );
            assertEquals("失败重试商品", productSearchRepository.findById(productId).orElseThrow().getName());
            verify(productSearchService, timeout(10000).times(2)).upsert(argThat(product -> product.id().equals(productId)));
            await().atMost(java.time.Duration.ofSeconds(5)).untilAsserted(() ->
                    assertTrue(redisTemplate.hasKey(redis.key("search:consumed:event-retry")))
            );
        } finally {
            doCallRealMethod().when(productSearchService).upsert(any());
        }
    }

    @Test
    void shouldRebuildIndexFromCurrentMySqlProducts() throws Exception {
        ProductResponse product = createProductWithSku("ES 启动补偿商品");
        productService.onShelf(product.id(), product.version());
        productOutboxPublisher.publishPending();
        verify(productSearchService, timeout(30000)).upsert(any());
        await().atMost(java.time.Duration.ofSeconds(30)).untilAsserted(() ->
                assertTrue(productSearchRepository.findById(product.id()).isPresent())
        );
        HttpResponse<String> deleteResponse = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(
                        TestResources.elasticsearch().uri() + "/" + TestResources.elasticsearch().indexName()
                                + "/_doc/" + product.id() + "?refresh=true"
                )).DELETE().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(200, deleteResponse.statusCode());
        rabbitTemplate.execute(channel -> {
            channel.queueDelete(ProductRabbitConfig.QUEUE);
            return null;
        });

        productService.reindexAll();
        productOutboxPublisher.publishPending();

        await().atMost(java.time.Duration.ofSeconds(30)).untilAsserted(() -> {
            assertTrue(productSearchRepository.findById(product.id()).isPresent());
            assertEquals(1, productSearchService.search(
                    1, 10, "ES 启动补偿商品", null, null, null, null, null, null
            ).total());
        });
    }

    @Test
    void shouldMoveFailedMessageToDeadLetterQueue() throws Exception {
        ProductEventMessage event = event(
                System.currentTimeMillis() + 2, "死信保存商品", "ON_SHELF", Instant.now(), "event-dead-letter"
        );
        doThrow(new IllegalStateException("Persistent Elasticsearch outage"))
                .when(productSearchService).upsert(any());
        try {
            rabbitTemplate.convertAndSend(
                    "product.events.exchange", "product.upsert", objectMapper.writeValueAsString(event)
            );

            await().atMost(java.time.Duration.ofSeconds(20)).untilAsserted(() -> {
                var message = rabbitTemplate.receive(ProductRabbitConfig.DEAD_LETTER_QUEUE, 100);
                assertTrue(message != null);
                String payload = new String(message.getBody(), java.nio.charset.StandardCharsets.UTF_8);
                assertTrue(payload.contains(event.eventId()));
            });
        } finally {
            doCallRealMethod().when(productSearchService).upsert(any());
        }
    }

    @AfterEach
    void cleanTestData() {
        rabbitTemplate.execute(channel -> {
            channel.queuePurge(ProductRabbitConfig.DEAD_LETTER_QUEUE);
            return null;
        });
        productSearchRepository.deleteAll();
        redis.clear();
        jdbcTemplate.update("DELETE FROM product_sku_spec");
        jdbcTemplate.update("DELETE FROM product_sku");
        jdbcTemplate.update("DELETE FROM product_outbox");
        jdbcTemplate.update("DELETE FROM product_spu");
        jdbcTemplate.update("DELETE FROM product_brand");
        jdbcTemplate.update("DELETE FROM product_category");
    }

    private ProductResponse createProductWithSku(String name) {
        CategoryEntity category = new CategoryEntity();
        category.setParentId(2L);
        category.setName("集成测试三级分类");
        category.setLevel(3);
        category.setPath("/1/2/3");
        category.setSort(0);
        category.setStatus(CategoryStatus.ENABLED);
        category.setVersion(0);
        category.setDeleted(0);
        categoryMapper.insert(category);

        BrandEntity brand = new BrandEntity();
        brand.setName("集成测试搜索品牌");
        brand.setEnglishName("Search Integration");
        brand.setFirstLetter("S");
        brand.setSort(0);
        brand.setStatus(BrandStatus.ENABLED);
        brand.setVersion(0);
        brand.setDeleted(0);
        brandMapper.insert(brand);

        ProductResponse product = productService.create(new ProductCreateRequest(
                category.getId(), brand.getId(), name, "集成测试副标题", "https://example.com/test.png", null
        ));
        ProductSkuEntity sku = new ProductSkuEntity();
        sku.setSpuId(product.id());
        sku.setSkuNo("SKU-" + product.id());
        sku.setSkuName(name + " 默认规格");
        sku.setSpecFingerprint("a".repeat(64));
        sku.setPrice(new BigDecimal("99.00"));
        sku.setStatus(SkuStatus.ENABLED);
        sku.setVersion(0);
        sku.setDeleted(0);
        productSkuMapper.insert(sku);
        return product;
    }

    private ProductEventMessage event(
            long productId,
            String name,
            String status,
            Instant updatedAt,
            String eventId
    ) {
        ProductEventMessage.SkuPayload sku = new ProductEventMessage.SkuPayload(
                productId + 1,
                "SKU-" + productId,
                name + " 默认规格",
                new BigDecimal("99.00"),
                null,
                null,
                null,
                "ENABLED",
                List.of()
        );
        ProductEventMessage.ProductPayload product = new ProductEventMessage.ProductPayload(
                productId,
                "SPU-" + productId,
                name,
                "集成测试",
                null,
                3L,
                "测试分类",
                List.of(1L, 2L, 3L),
                1L,
                "测试品牌",
                status,
                updatedAt,
                updatedAt,
                List.of(sku)
        );
        return new ProductEventMessage(eventId, "PRODUCT_UPSERT", String.valueOf(productId), updatedAt, product);
    }
}
