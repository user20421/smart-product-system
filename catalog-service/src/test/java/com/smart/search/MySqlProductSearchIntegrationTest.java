package com.smart.search;

import com.smart.catalog.CatalogServiceApplication;
import com.smart.common.api.CursorPageResponse;
import com.smart.common.api.PageResponse;
import com.smart.common.exception.BusinessException;
import com.smart.common.test.MySqlTestSupport;
import com.smart.product.controller.admin.request.ProductCreateRequest;
import com.smart.product.controller.admin.response.ProductResponse;
import com.smart.product.domain.enums.BrandStatus;
import com.smart.product.domain.enums.CategoryStatus;
import com.smart.product.domain.enums.SkuStatus;
import com.smart.product.infrastructure.mapper.BrandMapper;
import com.smart.product.infrastructure.mapper.CategoryMapper;
import com.smart.product.infrastructure.mapper.ProductOutboxMapper;
import com.smart.product.infrastructure.mapper.ProductSkuMapper;
import com.smart.product.infrastructure.mapper.ProductSkuSpecMapper;
import com.smart.product.infrastructure.po.BrandEntity;
import com.smart.product.infrastructure.po.CategoryEntity;
import com.smart.product.infrastructure.po.ProductSkuEntity;
import com.smart.product.infrastructure.po.ProductSkuSpecEntity;
import com.smart.product.service.ProductService;
import com.smart.search.controller.response.ProductSearchResponse;
import com.smart.search.service.ProductSearchService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(classes = CatalogServiceApplication.class)
@TestPropertySource(properties = {"search.backend=mysql", "search.replica.enabled=false"})
class MySqlProductSearchIntegrationTest extends MySqlTestSupport {

    @Autowired
    private ProductSearchService productSearchService;
    @Autowired
    private ProductService productService;
    @Autowired
    private CategoryMapper categoryMapper;
    @Autowired
    private BrandMapper brandMapper;
    @Autowired
    private ProductSkuMapper productSkuMapper;
    @Autowired
    private ProductSkuSpecMapper productSkuSpecMapper;
    @Autowired
    private ProductOutboxMapper productOutboxMapper;
    @Autowired
    private ApplicationContext applicationContext;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSearchMySqlWithoutElasticsearchComponents() {
        ProductResponse product = createOnShelfProduct();

        PageResponse<ProductSearchResponse> page = productSearchService.search(
                1, 10, "MySQL 搜索", product.categoryId(), product.brandId(),
                new BigDecimal("4000.00"), new BigDecimal("5000.00"), "颜色", "白色"
        );

        assertEquals(1, page.total());
        assertEquals(product.id(), page.records().get(0).id());
        assertEquals(new BigDecimal("4999.00"), page.records().get(0).minPrice());
        assertEquals("白色", page.records().get(0).skus().get(0).specs().get(0).value());
        assertEquals(product.id(), productSearchService.getById(product.id()).id());
        assertEquals(0, productOutboxMapper.selectCount(null));
        assertFalse(applicationContext.containsBean("productSearchRepository"));
        assertFalse(applicationContext.containsBean("productSearchListener"));
        assertFalse(applicationContext.containsBean("elasticsearchProductSearchService"));
        assertFalse(applicationContext.containsBean("productSearchIndexInitializer"));
    }

    @Test
    void shouldReflectOffShelfImmediatelyAndValidateFilters() {
        ProductResponse onShelf = createOnShelfProduct();

        productService.offShelf(onShelf.id(), onShelf.version());

        assertEquals(0, productSearchService.search(
                1, 10, "MySQL 搜索", null, null, null, null, null, null
        ).total());
        BusinessException notFound = assertThrows(
                BusinessException.class, () -> productSearchService.getById(onShelf.id())
        );
        assertEquals(HttpStatus.NOT_FOUND, notFound.getStatus());
        assertThrows(BusinessException.class, () -> productSearchService.search(
                1, 10, null, null, null, new BigDecimal("10"), new BigDecimal("1"), null, null
        ));
        assertThrows(BusinessException.class, () -> productSearchService.search(
                1, 10, null, null, null, null, null, "颜色", null
        ));
    }

    @Test
    void shouldTraverseCursorWithoutDuplicatesAndRejectInvalidRequests() {
        ProductResponse first = createOnShelfProduct();
        ProductResponse second = createOnShelfProduct(
                categoryMapper.selectById(first.categoryId()), brandMapper.selectById(first.brandId()),
                "MySQL 搜索手机二", "SKU-MYSQL-SEARCH-2", "c"
        );
        ProductResponse third = createOnShelfProduct(
                categoryMapper.selectById(first.categoryId()), brandMapper.selectById(first.brandId()),
                "MySQL 搜索手机三", "SKU-MYSQL-SEARCH-3", "d"
        );

        CursorPageResponse<ProductSearchResponse> firstPage = productSearchService.searchAfter(
                2, null, "MySQL 搜索", null, null, null, null, null, null
        );
        CursorPageResponse<ProductSearchResponse> secondPage = productSearchService.searchAfter(
                2, firstPage.nextCursor(), "MySQL 搜索", null, null, null, null, null, null
        );

        assertEquals(List.of(third.id(), second.id()), firstPage.records().stream().map(ProductSearchResponse::id).toList());
        assertEquals(List.of(first.id()), secondPage.records().stream().map(ProductSearchResponse::id).toList());
        assertFalse(secondPage.hasMore());
        assertEquals(null, secondPage.nextCursor());
        assertThrows(BusinessException.class, () -> productSearchService.searchAfter(
                2, firstPage.nextCursor(), "其他条件", null, null, null, null, null, null
        ));
        assertThrows(BusinessException.class, () -> productSearchService.search(
                1001, 10, null, null, null, null, null, null, null
        ));
    }

    private ProductResponse createOnShelfProduct() {
        CategoryEntity category = new CategoryEntity();
        category.setParentId(2L);
        category.setName("MySQL 搜索分类");
        category.setLevel(3);
        category.setPath("/");
        category.setSort(0);
        category.setStatus(CategoryStatus.ENABLED);
        category.setVersion(0);
        category.setDeleted(0);
        categoryMapper.insert(category);
        category.setPath("/1/2/" + category.getId() + "/");
        categoryMapper.updateById(category);

        BrandEntity brand = new BrandEntity();
        brand.setName("MySQL 搜索品牌");
        brand.setEnglishName("MySQL Search");
        brand.setFirstLetter("M");
        brand.setSort(0);
        brand.setStatus(BrandStatus.ENABLED);
        brand.setVersion(0);
        brand.setDeleted(0);
        brandMapper.insert(brand);

        return createOnShelfProduct(category, brand, "MySQL 搜索手机", "SKU-MYSQL-SEARCH", "b");
    }

    private ProductResponse createOnShelfProduct(
            CategoryEntity category,
            BrandEntity brand,
            String name,
            String skuNo,
            String fingerprint
    ) {
        ProductResponse product = productService.create(new ProductCreateRequest(
                category.getId(), brand.getId(), name, "本地搜索兜底",
                "https://example.com/mysql-search.png", null
        ));
        ProductSkuEntity sku = new ProductSkuEntity();
        sku.setSpuId(product.id());
        sku.setSkuNo(skuNo);
        sku.setSkuName(name + " 白色");
        sku.setSpecFingerprint(fingerprint.repeat(64));
        sku.setPrice(new BigDecimal("4999.00"));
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
        return productService.onShelf(product.id(), product.version());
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
}
