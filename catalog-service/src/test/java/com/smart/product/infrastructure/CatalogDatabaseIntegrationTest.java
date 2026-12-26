package com.smart.product.infrastructure;

import com.smart.common.test.MySqlContainerSupport;
import com.smart.product.domain.enums.BrandStatus;
import com.smart.product.domain.enums.CategoryStatus;
import com.smart.product.domain.enums.ProductStatus;
import com.smart.product.infrastructure.mapper.BrandMapper;
import com.smart.product.infrastructure.mapper.CategoryMapper;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.po.BrandEntity;
import com.smart.product.infrastructure.po.CategoryEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@SpringBootTest(classes = CatalogDatabaseIntegrationTest.DatabaseConfiguration.class)
class CatalogDatabaseIntegrationTest extends MySqlContainerSupport {

    @Autowired
    private CategoryMapper categoryMapper;
    @Autowired
    private BrandMapper brandMapper;
    @Autowired
    private ProductSpuMapper productSpuMapper;
    @Autowired
    private Flyway flyway;

    @Test
    void shouldMigrateSchemaAndCrudProduct() {
        CategoryEntity category = new CategoryEntity();
        category.setParentId(0L);
        category.setName("集成测试分类");
        category.setLevel(1);
        category.setPath("/");
        category.setSort(0);
        category.setStatus(CategoryStatus.ENABLED);
        category.setVersion(0);
        category.setDeleted(0);
        categoryMapper.insert(category);

        BrandEntity brand = new BrandEntity();
        brand.setName("集成测试品牌");
        brand.setEnglishName("Integration Test");
        brand.setFirstLetter("I");
        brand.setSort(0);
        brand.setStatus(BrandStatus.ENABLED);
        brand.setVersion(0);
        brand.setDeleted(0);
        brandMapper.insert(brand);

        ProductSpuEntity product = new ProductSpuEntity();
        product.setSpuNo("SPU-INTEGRATION-1");
        product.setCategoryId(category.getId());
        product.setBrandId(brand.getId());
        product.setName("集成测试商品");
        product.setStatus(ProductStatus.DRAFT);
        product.setVersion(0);
        product.setDeleted(0);
        productSpuMapper.insert(product);

        ProductSpuEntity saved = productSpuMapper.selectById(product.getId());
        assertNotNull(saved);
        assertEquals("集成测试商品", saved.getName());
        assertNotNull(saved.getCreatedAt());
        assertEquals("9", flyway.info().current().getVersion().getVersion());

        saved.setName("已更新的集成测试商品");
        productSpuMapper.updateById(saved);
        assertEquals("已更新的集成测试商品", productSpuMapper.selectById(product.getId()).getName());

        productSpuMapper.deleteById(product.getId());
        assertNull(productSpuMapper.selectById(product.getId()));
    }

    @Configuration(proxyBeanMethods = false)
    @MapperScan("com.smart.product.infrastructure.mapper")
    @ImportAutoConfiguration({
            DataSourceAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class,
            FlywayAutoConfiguration.class,
            com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration.class,
            com.smart.common.mybatis.MybatisPlusAutoConfiguration.class
    })
    static class DatabaseConfiguration {
    }
}
