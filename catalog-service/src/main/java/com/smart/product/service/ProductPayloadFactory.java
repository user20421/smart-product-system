package com.smart.product.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.exception.BusinessException;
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
import com.smart.search.infrastructure.messaging.ProductEventMessage;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class ProductPayloadFactory {

    private final ProductSpuMapper productSpuMapper;
    private final ProductSkuMapper productSkuMapper;
    private final ProductSkuSpecMapper productSkuSpecMapper;
    private final CategoryMapper categoryMapper;
    private final BrandMapper brandMapper;

    public ProductPayloadFactory(
            ProductSpuMapper productSpuMapper,
            ProductSkuMapper productSkuMapper,
            ProductSkuSpecMapper productSkuSpecMapper,
            CategoryMapper categoryMapper,
            BrandMapper brandMapper
    ) {
        this.productSpuMapper = productSpuMapper;
        this.productSkuMapper = productSkuMapper;
        this.productSkuSpecMapper = productSkuSpecMapper;
        this.categoryMapper = categoryMapper;
        this.brandMapper = brandMapper;
    }

    public ProductEventMessage.ProductPayload getProduct(Long productId) {
        ProductSpuEntity entity = productSpuMapper.selectById(productId);
        if (entity == null) {
            throw new BusinessException("PRODUCT_NOT_FOUND", "商品不存在：" + productId, HttpStatus.NOT_FOUND);
        }
        return getProducts(List.of(entity)).get(0);
    }

    public List<ProductEventMessage.ProductPayload> getProducts(List<ProductSpuEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        Set<Long> categoryIds = entities.stream().map(ProductSpuEntity::getCategoryId).collect(Collectors.toSet());
        Set<Long> brandIds = entities.stream().map(ProductSpuEntity::getBrandId).collect(Collectors.toSet());
        Set<Long> productIds = entities.stream().map(ProductSpuEntity::getId).collect(Collectors.toSet());
        Map<Long, CategoryEntity> categories = categoryMapper.selectByIds(categoryIds).stream()
                .collect(Collectors.toMap(CategoryEntity::getId, Function.identity()));
        Map<Long, BrandEntity> brands = brandMapper.selectByIds(brandIds).stream()
                .collect(Collectors.toMap(BrandEntity::getId, Function.identity()));
        List<ProductSkuEntity> skus = productSkuMapper.selectList(
                Wrappers.lambdaQuery(ProductSkuEntity.class)
                        .in(ProductSkuEntity::getSpuId, productIds)
                        .orderByAsc(ProductSkuEntity::getSpuId)
                        .orderByAsc(ProductSkuEntity::getId)
        );
        Map<Long, List<ProductSkuEntity>> skusByProduct = skus.stream()
                .collect(Collectors.groupingBy(ProductSkuEntity::getSpuId, LinkedHashMap::new, Collectors.toList()));
        Set<Long> skuIds = skus.stream().map(ProductSkuEntity::getId).collect(Collectors.toSet());
        Map<Long, List<ProductSkuSpecEntity>> specsBySku = skuIds.isEmpty()
                ? Map.of()
                : productSkuSpecMapper.selectList(
                        Wrappers.lambdaQuery(ProductSkuSpecEntity.class)
                                .in(ProductSkuSpecEntity::getSkuId, skuIds)
                                .orderByAsc(ProductSkuSpecEntity::getSkuId)
                                .orderByAsc(ProductSkuSpecEntity::getSort)
                ).stream().collect(Collectors.groupingBy(ProductSkuSpecEntity::getSkuId));

        return entities.stream()
                .map(entity -> toPayload(entity, categories, brands, skusByProduct, specsBySku))
                .toList();
    }

    private ProductEventMessage.ProductPayload toPayload(
            ProductSpuEntity entity,
            Map<Long, CategoryEntity> categories,
            Map<Long, BrandEntity> brands,
            Map<Long, List<ProductSkuEntity>> skusByProduct,
            Map<Long, List<ProductSkuSpecEntity>> specsBySku
    ) {
        CategoryEntity category = categories.get(entity.getCategoryId());
        BrandEntity brand = brands.get(entity.getBrandId());
        List<ProductEventMessage.SkuPayload> skus = skusByProduct.getOrDefault(entity.getId(), List.of()).stream()
                .map(sku -> toSkuPayload(sku, specsBySku))
                .toList();
        return new ProductEventMessage.ProductPayload(
                entity.getId(),
                entity.getSpuNo(),
                entity.getName(),
                entity.getSubTitle(),
                entity.getMainImage(),
                category.getId(),
                category.getName(),
                parseCategoryPath(category.getPath()),
                brand.getId(),
                brand.getName(),
                entity.getStatus().getCode(),
                toInstant(entity.getPublishedAt()),
                toInstant(entity.getUpdatedAt()),
                skus
        );
    }

    private ProductEventMessage.SkuPayload toSkuPayload(
            ProductSkuEntity sku,
            Map<Long, List<ProductSkuSpecEntity>> specsBySku
    ) {
        return new ProductEventMessage.SkuPayload(
                sku.getId(),
                sku.getSkuNo(),
                sku.getSkuName(),
                sku.getPrice(),
                sku.getMarketPrice(),
                sku.getBarcode(),
                sku.getImageUrl(),
                sku.getStatus().getCode(),
                specsBySku.getOrDefault(sku.getId(), List.of()).stream()
                        .map(spec -> new ProductEventMessage.SpecPayload(
                                spec.getSpecName(), spec.getSpecValue(), spec.getSort()
                        ))
                        .toList()
        );
    }

    private Instant toInstant(LocalDateTime value) {
        return value == null ? null : value.atZone(ZoneId.systemDefault()).toInstant();
    }

    private List<Long> parseCategoryPath(String path) {
        return Arrays.stream(path.split("/"))
                .filter(part -> !part.isBlank())
                .map(Long::valueOf)
                .toList();
    }
}
