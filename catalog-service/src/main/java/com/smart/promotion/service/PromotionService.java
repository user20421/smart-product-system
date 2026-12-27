package com.smart.promotion.service;

import com.smart.inventory.api.InventoryClient;
import com.smart.inventory.api.dto.InventoryAvailabilityRequest;
import com.smart.inventory.api.dto.InventoryAvailabilityResponse;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.product.service.ProductPayloadFactory;
import com.smart.promotion.controller.response.PromotionProductResponse;
import com.smart.promotion.controller.response.PromotionSkuResponse;
import com.smart.promotion.controller.response.PromotionWindowResponse;
import com.smart.search.infrastructure.messaging.ProductEventMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PromotionService {

    private static final BigDecimal DISCOUNT = new BigDecimal("0.70");

    private final ProductSpuMapper productSpuMapper;
    private final ProductPayloadFactory productPayloadFactory;
    private final InventoryClient inventoryClient;
    private final PromotionCacheService promotionCacheService;
    private final Clock clock;
    private final String selectionSeed;

    public PromotionService(
            ProductSpuMapper productSpuMapper,
            ProductPayloadFactory productPayloadFactory,
            InventoryClient inventoryClient,
            PromotionCacheService promotionCacheService,
            Clock clock,
            @Value("${promotion.selection-seed:smart-product-promotion}") String selectionSeed
    ) {
        this.productSpuMapper = productSpuMapper;
        this.productPayloadFactory = productPayloadFactory;
        this.inventoryClient = inventoryClient;
        this.promotionCacheService = promotionCacheService;
        this.clock = clock;
        this.selectionSeed = selectionSeed;
    }

    public PromotionWindowResponse getCurrentPromotion() {
        LocalDateTime startAt = currentWindowStart();
        return promotionCacheService.get(startAt, () -> buildWindow(startAt));
    }

    public BigDecimal getEffectivePrice(Long spuId, Long skuId, BigDecimal originalPrice) {
        boolean active = getCurrentPromotion().products().stream()
                .anyMatch(product -> product.id().equals(spuId)
                        && product.skus().stream().anyMatch(sku -> sku.id().equals(skuId)));
        return active ? discount(originalPrice) : originalPrice;
    }

    public void evictCurrentWindow() {
        promotionCacheService.evict(currentWindowStart());
    }

    private PromotionWindowResponse buildWindow(LocalDateTime startAt) {
        List<ProductSpuEntity> entities = productSpuMapper.selectList(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.lambdaQuery(ProductSpuEntity.class)
                        .eq(ProductSpuEntity::getStatus, com.smart.product.domain.enums.ProductStatus.ON_SHELF)
                        .orderByDesc(ProductSpuEntity::getUpdatedAt)
        );
        List<ProductEventMessage.ProductPayload> candidates = productPayloadFactory.getProducts(entities);
        Set<Long> skuIds = candidates.stream()
                .flatMap(product -> product.skus().stream())
                .filter(sku -> "ENABLED".equals(sku.status()))
                .map(ProductEventMessage.SkuPayload::id)
                .collect(Collectors.toSet());
        Map<Long, InventoryAvailabilityResponse> availability = skuIds.isEmpty()
                ? Map.of()
                : inventoryClient.getAvailability(new InventoryAvailabilityRequest(skuIds)).stream()
                        .collect(Collectors.toMap(InventoryAvailabilityResponse::skuId, Function.identity()));

        List<PromotionProductResponse> products = candidates.stream()
                .map(product -> toPromotionProduct(product, availability))
                .filter(product -> !product.skus().isEmpty())
                .sorted(Comparator.comparing(product -> stableHash(startAt, product.id())))
                .limit(3)
                .toList();
        return new PromotionWindowResponse(startAt, startAt.plusMinutes(30), products);
    }

    private PromotionProductResponse toPromotionProduct(
            ProductEventMessage.ProductPayload product,
            Map<Long, InventoryAvailabilityResponse> availability
    ) {
        List<PromotionSkuResponse> skus = product.skus().stream()
                .filter(sku -> "ENABLED".equals(sku.status()))
                .filter(sku -> availability.containsKey(sku.id()) && availability.get(sku.id()).availableQty() > 0)
                .map(this::toPromotionSku)
                .toList();
        return new PromotionProductResponse(
                product.id(),
                product.spuNo(),
                product.name(),
                product.subTitle(),
                product.mainImage(),
                product.categoryName(),
                product.brandName(),
                minPrice(skus, false),
                maxPrice(skus, false),
                minPrice(skus, true),
                maxPrice(skus, true),
                skus
        );
    }

    private PromotionSkuResponse toPromotionSku(ProductEventMessage.SkuPayload sku) {
        return new PromotionSkuResponse(
                sku.id(),
                sku.skuNo(),
                sku.skuName(),
                sku.price(),
                discount(sku.price()),
                sku.imageUrl(),
                sku.specs().stream()
                        .map(spec -> new com.smart.product.api.dto.SkuSpecDTO(spec.name(), spec.value()))
                        .toList()
        );
    }

    private BigDecimal discount(BigDecimal price) {
        return price.multiply(DISCOUNT).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal minPrice(List<PromotionSkuResponse> skus, boolean promotion) {
        return skus.stream()
                .map(sku -> promotion ? sku.promotionPrice() : sku.originalPrice())
                .min(BigDecimal::compareTo)
                .orElse(null);
    }

    private BigDecimal maxPrice(List<PromotionSkuResponse> skus, boolean promotion) {
        return skus.stream()
                .map(sku -> promotion ? sku.promotionPrice() : sku.originalPrice())
                .max(BigDecimal::compareTo)
                .orElse(null);
    }

    private LocalDateTime currentWindowStart() {
        LocalDateTime now = LocalDateTime.now(clock);
        return now.withMinute(now.getMinute() < 30 ? 0 : 30).withSecond(0).withNano(0);
    }

    private String stableHash(LocalDateTime startAt, Long productId) {
        try {
            String value = startAt + ":" + selectionSeed + ":" + productId;
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8))) + ":" + productId;
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("无法生成活动商品顺序", exception);
        }
    }
}
