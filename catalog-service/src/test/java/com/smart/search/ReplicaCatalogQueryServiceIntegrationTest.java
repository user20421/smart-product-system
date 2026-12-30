package com.smart.search;

import com.smart.catalog.CatalogServiceApplication;
import com.smart.product.service.ProductPayloadFactory;
import com.smart.search.domain.StorefrontProductQuery;
import com.smart.search.service.MySqlProductSearchService;
import com.smart.search.service.ProductSearchCountService;
import com.smart.search.service.ReplicaCatalogQueryService;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.mapper.ProductSkuMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(classes = CatalogServiceApplication.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.nacos.config.import-check.enabled=false",
        "spring.cloud.sentinel.enabled=false",
        "spring.cloud.circuitbreaker.sentinel.enabled=false",
        "search.backend=mysql",
        "storage.enabled=false"
})
class ReplicaCatalogQueryServiceIntegrationTest {

    private static final long PRODUCT_ID = 999000000001L;
    private static final long SKU_ID = 999000000002L;

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private ReplicaCatalogQueryService replicaCatalogQueryService;
    @Autowired
    private ProductSpuMapper productSpuMapper;
    @Autowired
    private ProductSkuMapper productSkuMapper;
    @Autowired
    private ProductPayloadFactory productPayloadFactory;
    @Autowired
    private ProductSearchCountService productSearchCountService;

    @BeforeEach
    void createProductOnPrimary() {
        deleteProduct();
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 0, 0);
        jdbcTemplate.update("""
                INSERT INTO product_spu (
                    id, spu_no, category_id, brand_id, name, sub_title, main_image, detail_html,
                    status, published_at, created_at, created_by, updated_at, updated_by, version, deleted
                ) VALUES (?, ?, 1110, 200, ?, ?, NULL, NULL, 'ON_SHELF', ?, ?, 0, ?, 0, 0, 0)
                """,
                PRODUCT_ID, "REPLICA-IT-SPU", "主从集成测试商品", "REPLICA-IT-SPU", now, now, now
        );
        jdbcTemplate.update("""
                INSERT INTO product_sku (
                    id, spu_id, sku_no, sku_name, spec_fingerprint, price, market_price, barcode,
                    image_url, status, created_at, created_by, updated_at, updated_by, version, deleted
                ) VALUES (?, ?, ?, ?, ?, 99.00, 109.00, 'REPLICA-IT-BARCODE', NULL, 'ENABLED', ?, 0, ?, 0, 0, 0)
                """,
                SKU_ID, PRODUCT_ID, "REPLICA-IT-SKU", "主从集成测试商品 标准版", "r".repeat(64), now, now
        );
        jdbcTemplate.update(
                "INSERT INTO product_sku_spec (id, sku_id, spec_name, spec_value, sort) VALUES (?, ?, '版本', '标准版', 1)",
                SKU_ID + 1, SKU_ID
        );
        await().untilAsserted(() -> assertTrue(replicaCatalogQueryService.isAvailable()));
    }

    @AfterEach
    void deleteProduct() {
        jdbcTemplate.update("DELETE FROM product_sku_spec WHERE sku_id = ?", SKU_ID);
        jdbcTemplate.update("DELETE FROM product_sku WHERE id = ?", SKU_ID);
        jdbcTemplate.update("DELETE FROM product_spu WHERE id = ?", PRODUCT_ID);
    }

    @Test
    void shouldReadProductCategoryAndBrandFromReplica() {
        StorefrontProductQuery query = new StorefrontProductQuery(
                "REPLICA-IT-SPU", null, null, null, null, null, null, 0, 10, null, null
        );

        await().untilAsserted(() -> {
            assertEquals(1, replicaCatalogQueryService.countStorefront(query).orElseThrow());
            assertEquals(PRODUCT_ID, replicaCatalogQueryService.selectStorefrontPage(query)
                    .orElseThrow().getFirst().getId());
        });
        assertFalse(replicaCatalogQueryService.selectEnabledCategories().orElseThrow().isEmpty());
        assertFalse(replicaCatalogQueryService.selectEnabledBrands().orElseThrow().isEmpty());
    }

    @Test
    void shouldFallbackToPrimaryWhenReplicaUnavailable() {
        ReplicaCatalogQueryService unavailable = new ReplicaCatalogQueryService(
                "127.0.0.1", 1, "smart_product_catalog", "invalid", "invalid", 5, true
        );
        MySqlProductSearchService service = new MySqlProductSearchService(
                productSpuMapper, productSkuMapper, productPayloadFactory, productSearchCountService, unavailable
        );

        var page = service.search(1, 10, "REPLICA-IT-SPU", null, null, null, null, null, null);

        assertEquals(1, page.total());
        assertEquals(PRODUCT_ID, page.records().getFirst().id());
        unavailable.close();
    }
}
