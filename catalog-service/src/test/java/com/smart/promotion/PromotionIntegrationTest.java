package com.smart.promotion;

import com.smart.catalog.CatalogServiceApplication;
import com.smart.common.test.MySqlTestSupport;
import com.smart.common.test.RedisTestResource;
import com.smart.common.test.TestResources;
import com.smart.inventory.api.InventoryClient;
import com.smart.inventory.api.dto.InventoryAvailabilityRequest;
import com.smart.inventory.api.dto.InventoryAvailabilityResponse;
import com.smart.product.api.dto.SkuDTO;
import com.smart.product.controller.admin.request.ProductCreateRequest;
import com.smart.product.controller.admin.response.ProductResponse;
import com.smart.product.domain.enums.BrandStatus;
import com.smart.product.domain.enums.CategoryStatus;
import com.smart.product.domain.enums.SkuStatus;
import com.smart.product.infrastructure.mapper.BrandMapper;
import com.smart.product.infrastructure.mapper.CategoryMapper;
import com.smart.product.infrastructure.mapper.ProductSkuMapper;
import com.smart.product.infrastructure.mapper.ProductSkuSpecMapper;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.po.BrandEntity;
import com.smart.product.infrastructure.po.CategoryEntity;
import com.smart.product.infrastructure.po.ProductSkuEntity;
import com.smart.product.infrastructure.po.ProductSkuSpecEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.product.service.ProductService;
import com.smart.product.service.ProductSkuService;
import com.smart.promotion.controller.response.PromotionProductResponse;
import com.smart.promotion.controller.response.PromotionWindowResponse;
import com.smart.promotion.service.PromotionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = CatalogServiceApplication.class)
@TestPropertySource(properties = {"search.backend=mysql", "search.replica.enabled=false"})
class PromotionIntegrationTest extends MySqlTestSupport {

    private static RedisTestResource redis;

    @MockitoBean
    private InventoryClient inventoryClient;
    @MockitoBean
    private Clock clock;

    @Autowired
    private PromotionService promotionService;
    @Autowired
    private ProductService productService;
    @Autowired
    private ProductSkuService productSkuService;
    @Autowired
    private CategoryMapper categoryMapper;
    @Autowired
    private BrandMapper brandMapper;
    @Autowired
    private ProductSpuMapper productSpuMapper;
    @Autowired
    private ProductSkuMapper productSkuMapper;
    @Autowired
    private ProductSkuSpecMapper productSkuSpecMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeAll
    static void setUpResources() {
        redis = TestResources.redis();
    }

    @DynamicPropertySource
    static void promotionProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", () -> TestResources.redis().host());
        registry.add("spring.data.redis.port", () -> TestResources.redis().port());
        registry.add("spring.data.redis.password", () -> TestResources.redis().password());
        registry.add("spring.data.redis.database", () -> TestResources.redis().database());
        registry.add("promotion.cache-prefix", () -> TestResources.redis().keyPrefix() + "promotion:window:");
    }

    @BeforeEach
    void setUp() {
        redis.clear();
        reset(inventoryClient, clock);
        when(clock.instant()).thenReturn(Instant.parse("2026-12-27T10:10:00Z"));
        when(clock.getZone()).thenReturn(ZoneId.of("Asia/Shanghai"));
        when(inventoryClient.getAvailability(any())).thenAnswer(invocation -> {
            InventoryAvailabilityRequest request = invocation.getArgument(0);
            return request.skuIds().stream()
                    .map(skuId -> new InventoryAvailabilityResponse(skuId, 10L, 0L))
                    .toList();
        });
    }

    @AfterEach
    void cleanTestData() {
        jdbcTemplate.update("DELETE FROM product_sku_spec");
        jdbcTemplate.update("DELETE FROM product_sku");
        jdbcTemplate.update("DELETE FROM product_outbox");
        jdbcTemplate.update("DELETE FROM product_spu");
        jdbcTemplate.update("DELETE FROM product_brand");
        jdbcTemplate.update("DELETE FROM product_category");
    }

    @Test
    void shouldSelectUnifiedPromotionAndApplyPrice() {
        List<ProductSkuEntity> candidates = createProducts(4);

        PromotionWindowResponse first = promotionService.getCurrentPromotion();
        PromotionWindowResponse second = promotionService.getCurrentPromotion();

        assertEquals(3, first.products().size());
        assertEquals(productIds(first), productIds(second));
        for (PromotionProductResponse product : first.products()) {
            for (var sku : product.skus()) {
                assertEquals(sku.originalPrice().multiply(new BigDecimal("0.70")).setScale(2), sku.promotionPrice());
                SkuDTO internalSku = productSkuService.getInternalSku(sku.id());
                assertEquals(sku.promotionPrice(), internalSku.price());
            }
        }
        Set<Long> activeIds = first.products().stream().map(PromotionProductResponse::id).collect(Collectors.toSet());
        candidates.stream()
                .filter(candidate -> !activeIds.contains(candidate.getSpuId()))
                .forEach(candidate -> assertEquals(
                        candidate.getPrice(),
                        promotionService.getEffectivePrice(candidate.getSpuId(), candidate.getId(), candidate.getPrice())
                ));
        verify(inventoryClient, times(1)).getAvailability(any());

        ProductSkuEntity offShelf = candidates.stream()
                .filter(candidate -> activeIds.contains(candidate.getSpuId()))
                .findFirst()
                .orElseThrow();
        ProductSpuEntity spu = productSpuMapper.selectById(offShelf.getSpuId());
        productService.offShelf(spu.getId(), spu.getVersion());
        PromotionWindowResponse changed = promotionService.getCurrentPromotion();
        assertFalse(changed.products().stream().anyMatch(product -> product.id().equals(offShelf.getSpuId())));
        verify(inventoryClient, times(2)).getAvailability(any());
    }

    @Test
    void shouldCacheEmptyPromotionToAvoidPenetration() {
        ProductSkuEntity candidate = createProducts(1).get(0);
        doReturn(List.of()).when(inventoryClient).getAvailability(any());

        PromotionWindowResponse first = promotionService.getCurrentPromotion();
        PromotionWindowResponse second = promotionService.getCurrentPromotion();

        assertTrue(first.products().isEmpty());
        assertTrue(second.products().isEmpty());
        assertEquals(candidate.getPrice(), promotionService.getEffectivePrice(
                candidate.getSpuId(), candidate.getId(), candidate.getPrice()
        ));
        verify(inventoryClient, times(1)).getAvailability(any());
    }

    @Test
    void shouldRebuildCacheOnceWhenRequestsArriveTogether() throws Exception {
        createProducts(4);
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<PromotionWindowResponse>> tasks = IntStream.range(0, 8)
                    .mapToObj(index -> (Callable<PromotionWindowResponse>) promotionService::getCurrentPromotion)
                    .toList();
            List<Future<PromotionWindowResponse>> results = executor.invokeAll(tasks);

            List<Long> expected = productIds(results.get(0).get());
            for (Future<PromotionWindowResponse> result : results) {
                assertEquals(expected, productIds(result.get()));
            }
            verify(inventoryClient, times(1)).getAvailability(any());
        } finally {
            executor.shutdownNow();
        }
    }

    private List<Long> productIds(PromotionWindowResponse response) {
        return response.products().stream().map(PromotionProductResponse::id).toList();
    }

    private List<ProductSkuEntity> createProducts(int count) {
        CategoryEntity category = new CategoryEntity();
        category.setParentId(2L);
        category.setName("活动测试分类");
        category.setLevel(3);
        category.setPath("/1/2/3/");
        category.setSort(0);
        category.setStatus(CategoryStatus.ENABLED);
        category.setVersion(0);
        category.setDeleted(0);
        categoryMapper.insert(category);

        List<ProductSkuEntity> result = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            BrandEntity brand = new BrandEntity();
            brand.setName("活动品牌" + index);
            brand.setEnglishName("Promotion Brand " + index);
            brand.setFirstLetter("P");
            brand.setSort(index);
            brand.setStatus(BrandStatus.ENABLED);
            brand.setVersion(0);
            brand.setDeleted(0);
            brandMapper.insert(brand);

            ProductResponse product = productService.create(new ProductCreateRequest(
                    category.getId(), brand.getId(), "活动商品" + index, "活动测试副标题",
                    "https://example.com/promotion.png", null
            ));
            ProductSkuEntity sku = new ProductSkuEntity();
            sku.setSpuId(product.id());
            sku.setSkuNo("SKU-PROMOTION-" + index);
            sku.setSkuName("活动商品" + index + " 默认规格");
            sku.setSpecFingerprint("a".repeat(64));
            sku.setPrice(new BigDecimal("100.00").add(BigDecimal.valueOf(index * 10L)));
            sku.setStatus(SkuStatus.ENABLED);
            sku.setVersion(0);
            sku.setDeleted(0);
            productSkuMapper.insert(sku);

            ProductSkuSpecEntity spec = new ProductSkuSpecEntity();
            spec.setSkuId(sku.getId());
            spec.setSpecName("颜色");
            spec.setSpecValue("白色");
            spec.setSort(1);
            productSkuSpecMapper.insert(spec);
            productService.onShelf(product.id(), product.version());
            result.add(sku);
        }
        return result;
    }
}
