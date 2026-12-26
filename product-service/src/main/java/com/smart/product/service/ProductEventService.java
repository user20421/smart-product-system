package com.smart.product.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.common.exception.BusinessException;
import com.smart.product.infrastructure.mapper.BrandMapper;
import com.smart.product.infrastructure.mapper.CategoryMapper;
import com.smart.product.infrastructure.mapper.ProductOutboxMapper;
import com.smart.product.infrastructure.mapper.ProductSkuMapper;
import com.smart.product.infrastructure.mapper.ProductSkuSpecMapper;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.po.BrandEntity;
import com.smart.product.infrastructure.po.CategoryEntity;
import com.smart.product.infrastructure.po.ProductOutboxEntity;
import com.smart.product.infrastructure.po.ProductSkuEntity;
import com.smart.product.infrastructure.po.ProductSkuSpecEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ProductEventService {

    private final ProductOutboxMapper productOutboxMapper;
    private final ProductSpuMapper productSpuMapper;
    private final ProductSkuMapper productSkuMapper;
    private final ProductSkuSpecMapper productSkuSpecMapper;
    private final CategoryMapper categoryMapper;
    private final BrandMapper brandMapper;
    private final ObjectMapper objectMapper;

    public ProductEventService(
            ProductOutboxMapper productOutboxMapper,
            ProductSpuMapper productSpuMapper,
            ProductSkuMapper productSkuMapper,
            ProductSkuSpecMapper productSkuSpecMapper,
            CategoryMapper categoryMapper,
            BrandMapper brandMapper,
            ObjectMapper objectMapper
    ) {
        this.productOutboxMapper = productOutboxMapper;
        this.productSpuMapper = productSpuMapper;
        this.productSkuMapper = productSkuMapper;
        this.productSkuSpecMapper = productSkuSpecMapper;
        this.categoryMapper = categoryMapper;
        this.brandMapper = brandMapper;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public void recordProductUpsert(Long productId) {
        String eventId = UUID.randomUUID().toString();
        String payload = buildEventPayload(eventId, productId);

        ProductOutboxEntity outbox = new ProductOutboxEntity();
        outbox.setEventId(eventId);
        outbox.setEventType("PRODUCT_UPSERT");
        outbox.setAggregateId(String.valueOf(productId));
        outbox.setPayload(payload);
        outbox.setStatus("PENDING");
        outbox.setRetryCount(0);
        outbox.setNextRetryAt(LocalDateTime.now());
        outbox.setCreatedAt(LocalDateTime.now());
        outbox.setVersion(0);
        productOutboxMapper.insert(outbox);
    }

    @Transactional(rollbackFor = Exception.class)
    public int recordAllProducts() {
        List<Long> productIds = productSpuMapper.selectList(null).stream()
                .map(ProductSpuEntity::getId)
                .toList();
        for (Long productId : productIds) {
            recordProductUpsert(productId);
        }
        return productIds.size();
    }

    private String buildEventPayload(String eventId, Long productId) {
        ProductSpuEntity entity = productSpuMapper.selectById(productId);
        if (entity == null) {
            throw new BusinessException("PRODUCT_NOT_FOUND", "商品不存在：" + productId, HttpStatus.NOT_FOUND);
        }
        CategoryEntity category = categoryMapper.selectById(entity.getCategoryId());
        BrandEntity brand = brandMapper.selectById(entity.getBrandId());
        List<ProductSkuEntity> skus = productSkuMapper.selectList(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.lambdaQuery(ProductSkuEntity.class)
                        .eq(ProductSkuEntity::getSpuId, productId)
                        .orderByAsc(ProductSkuEntity::getId)
        );

        Set<Long> skuIds = skus.stream().map(ProductSkuEntity::getId).collect(Collectors.toSet());
        Map<Long, List<ProductSkuSpecEntity>> specsBySku = skuIds.isEmpty()
                ? Map.of()
                : productSkuSpecMapper.selectList(
                        com.baomidou.mybatisplus.core.toolkit.Wrappers.lambdaQuery(ProductSkuSpecEntity.class)
                                .in(ProductSkuSpecEntity::getSkuId, skuIds)
                                .orderByAsc(ProductSkuSpecEntity::getSort)
                ).stream().collect(Collectors.groupingBy(ProductSkuSpecEntity::getSkuId));

        Map<String, Object> product = new LinkedHashMap<>();
        product.put("id", entity.getId());
        product.put("spuNo", entity.getSpuNo());
        product.put("name", entity.getName());
        product.put("subTitle", entity.getSubTitle());
        product.put("mainImage", entity.getMainImage());
        product.put("categoryId", category.getId());
        product.put("categoryName", category.getName());
        product.put("categoryPath", parseCategoryPath(category.getPath()));
        product.put("brandId", brand.getId());
        product.put("brandName", brand.getName());
        product.put("status", entity.getStatus().getCode());
        product.put("publishedAt", toInstant(entity.getPublishedAt()));
        product.put("updatedAt", toInstant(entity.getUpdatedAt()));
        product.put("skus", skus.stream().map(sku -> toSkuPayload(sku, specsBySku)).toList());

        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", eventId);
        event.put("eventType", "PRODUCT_UPSERT");
        event.put("aggregateId", String.valueOf(productId));
        event.put("occurredAt", Instant.now().toString());
        event.put("product", product);
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("商品事件序列化失败", exception);
        }
    }

    private Map<String, Object> toSkuPayload(
            ProductSkuEntity sku,
            Map<Long, List<ProductSkuSpecEntity>> specsBySku
    ) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", sku.getId());
        payload.put("skuNo", sku.getSkuNo());
        payload.put("skuName", sku.getSkuName());
        payload.put("price", sku.getPrice());
        payload.put("marketPrice", sku.getMarketPrice());
        payload.put("barcode", sku.getBarcode());
        payload.put("imageUrl", sku.getImageUrl());
        payload.put("status", sku.getStatus().getCode());
        payload.put("specs", specsBySku.getOrDefault(sku.getId(), List.of()).stream()
                .map(spec -> {
                    Map<String, Object> specPayload = new LinkedHashMap<String, Object>();
                    specPayload.put("name", spec.getSpecName());
                    specPayload.put("value", spec.getSpecValue());
                    specPayload.put("sort", spec.getSort());
                    return specPayload;
                })
                .toList());
        return payload;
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
