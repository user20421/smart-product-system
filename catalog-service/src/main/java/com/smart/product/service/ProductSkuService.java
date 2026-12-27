package com.smart.product.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.exception.BusinessException;
import com.smart.product.api.dto.SkuDTO;
import com.smart.product.api.dto.SkuSpecDTO;
import com.smart.product.controller.admin.request.SkuCreateRequest;
import com.smart.product.controller.admin.request.SkuSpecRequest;
import com.smart.product.controller.admin.request.SkuUpdateRequest;
import com.smart.product.controller.admin.response.SkuResponse;
import com.smart.product.controller.admin.response.SkuSpecResponse;
import com.smart.product.domain.ProductDomainService;
import com.smart.product.domain.ProductSkuDomainService;
import com.smart.product.domain.model.SkuSpec;
import com.smart.product.infrastructure.mapper.ProductSkuMapper;
import com.smart.product.infrastructure.mapper.ProductSkuSpecMapper;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.po.ProductSkuEntity;
import com.smart.product.infrastructure.po.ProductSkuSpecEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.promotion.service.PromotionService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ProductSkuService {

    private final ProductSkuMapper productSkuMapper;
    private final ProductSkuSpecMapper productSkuSpecMapper;
    private final ProductSpuMapper productSpuMapper;
    private final ProductDomainService productDomainService;
    private final ProductSkuDomainService productSkuDomainService;
    private final ProductEventService productEventService;
    private final PromotionService promotionService;

    public ProductSkuService(
            ProductSkuMapper productSkuMapper,
            ProductSkuSpecMapper productSkuSpecMapper,
            ProductSpuMapper productSpuMapper,
            ProductDomainService productDomainService,
            ProductSkuDomainService productSkuDomainService,
            ProductEventService productEventService,
            PromotionService promotionService
    ) {
        this.productSkuMapper = productSkuMapper;
        this.productSkuSpecMapper = productSkuSpecMapper;
        this.productSpuMapper = productSpuMapper;
        this.productDomainService = productDomainService;
        this.productSkuDomainService = productSkuDomainService;
        this.productEventService = productEventService;
        this.promotionService = promotionService;
    }

    @Transactional(rollbackFor = Exception.class)
    public SkuResponse create(Long spuId, SkuCreateRequest request) {
        ProductSpuEntity spu = getRequiredSpu(spuId);
        productDomainService.validateEditable(spu);

        List<SkuSpec> specs = productSkuDomainService.normalizeSpecs(toDomainSpecs(request.specs()));
        productSkuDomainService.validatePrices(request.price(), request.marketPrice());
        String fingerprint = productSkuDomainService.fingerprint(specs);
        String barcode = normalizeOptional(request.barcode());
        ensureUniqueFingerprint(spuId, fingerprint, null);
        ensureUniqueBarcode(barcode, null);

        Long skuId = IdWorker.getId();
        ProductSkuEntity entity = new ProductSkuEntity();
        entity.setId(skuId);
        entity.setSpuId(spuId);
        entity.setSkuNo("SKU" + skuId);
        entity.setSkuName(productSkuDomainService.buildSkuName(spu.getName(), specs));
        entity.setSpecFingerprint(fingerprint);
        entity.setPrice(request.price());
        entity.setMarketPrice(request.marketPrice());
        entity.setBarcode(barcode);
        entity.setImageUrl(normalizeOptional(request.imageUrl()));
        entity.setStatus(request.status());
        entity.setVersion(0);
        entity.setDeleted(0);

        productSkuMapper.insert(entity);
        insertSpecs(skuId, specs);
        productEventService.recordProductUpsert(spuId);
        return toResponse(getRequiredSku(skuId));
    }

    @Transactional(rollbackFor = Exception.class)
    public SkuResponse update(Long skuId, SkuUpdateRequest request) {
        ProductSkuEntity entity = getRequiredSku(skuId);
        ProductSpuEntity spu = getRequiredSpu(entity.getSpuId());
        productDomainService.validateEditable(spu);

        List<SkuSpec> specs = productSkuDomainService.normalizeSpecs(toDomainSpecs(request.specs()));
        productSkuDomainService.validatePrices(request.price(), request.marketPrice());
        String fingerprint = productSkuDomainService.fingerprint(specs);
        String barcode = normalizeOptional(request.barcode());
        ensureUniqueFingerprint(entity.getSpuId(), fingerprint, skuId);
        ensureUniqueBarcode(barcode, skuId);

        entity.setSkuName(productSkuDomainService.buildSkuName(spu.getName(), specs));
        entity.setSpecFingerprint(fingerprint);
        entity.setPrice(request.price());
        entity.setMarketPrice(request.marketPrice());
        entity.setBarcode(barcode);
        entity.setImageUrl(normalizeOptional(request.imageUrl()));
        entity.setStatus(request.status());
        entity.setVersion(request.version());

        int affectedRows = productSkuMapper.updateById(entity);
        if (affectedRows == 0) {
            throw new BusinessException(
                    "SKU_VERSION_CONFLICT",
                    "SKU已被其他用户修改，请刷新后重试",
                    HttpStatus.CONFLICT
            );
        }

        productSkuSpecMapper.delete(
                Wrappers.lambdaQuery(ProductSkuSpecEntity.class)
                        .eq(ProductSkuSpecEntity::getSkuId, skuId)
        );
        insertSpecs(skuId, specs);
        productEventService.recordProductUpsert(entity.getSpuId());
        return toResponse(getRequiredSku(skuId));
    }

    @Transactional(readOnly = true)
    public SkuResponse getById(Long skuId) {
        return toResponse(getRequiredSku(skuId));
    }

    @Transactional(readOnly = true)
    public SkuDTO getInternalSku(Long skuId) {
        ProductSkuEntity sku = getRequiredSku(skuId);
        ProductSpuEntity spu = getRequiredSpu(sku.getSpuId());
        List<SkuSpecDTO> specs = productSkuSpecMapper.selectList(
                        Wrappers.lambdaQuery(ProductSkuSpecEntity.class)
                                .eq(ProductSkuSpecEntity::getSkuId, skuId)
                                .orderByAsc(ProductSkuSpecEntity::getSort)
                ).stream()
                .map(spec -> new SkuSpecDTO(spec.getSpecName(), spec.getSpecValue()))
                .toList();
        return new SkuDTO(
                sku.getId(),
                spu.getId(),
                spu.getName(),
                spu.getStatus().getCode(),
                sku.getSkuNo(),
                sku.getSkuName(),
                promotionService.getEffectivePrice(sku.getSpuId(), sku.getId(), sku.getPrice()),
                sku.getImageUrl(),
                sku.getStatus().getCode(),
                specs
        );
    }

    @Transactional(readOnly = true)
    public List<SkuResponse> getBySpuId(Long spuId) {
        getRequiredSpu(spuId);
        List<ProductSkuEntity> entities = productSkuMapper.selectList(
                Wrappers.lambdaQuery(ProductSkuEntity.class)
                        .eq(ProductSkuEntity::getSpuId, spuId)
                        .orderByAsc(ProductSkuEntity::getId)
        );
        return toResponses(entities);
    }

    private ProductSkuEntity getRequiredSku(Long skuId) {
        ProductSkuEntity entity = productSkuMapper.selectById(skuId);
        if (entity == null) {
            throw new BusinessException(
                    "SKU_NOT_FOUND",
                    "SKU不存在：" + skuId,
                    HttpStatus.NOT_FOUND
            );
        }
        return entity;
    }

    private ProductSpuEntity getRequiredSpu(Long spuId) {
        ProductSpuEntity entity = productSpuMapper.selectById(spuId);
        if (entity == null) {
            throw new BusinessException(
                    "PRODUCT_NOT_FOUND",
                    "商品不存在：" + spuId,
                    HttpStatus.NOT_FOUND
            );
        }
        return entity;
    }

    private void ensureUniqueFingerprint(Long spuId, String fingerprint, Long excludedId) {
        boolean exists = productSkuMapper.exists(
                Wrappers.lambdaQuery(ProductSkuEntity.class)
                        .eq(ProductSkuEntity::getSpuId, spuId)
                        .eq(ProductSkuEntity::getSpecFingerprint, fingerprint)
                        .ne(excludedId != null, ProductSkuEntity::getId, excludedId)
        );
        if (exists) {
            throw new BusinessException(
                    "SKU_SPEC_CONFLICT",
                    "当前商品下已存在相同规格组合的SKU",
                    HttpStatus.CONFLICT
            );
        }
    }

    private void ensureUniqueBarcode(String barcode, Long excludedId) {
        if (barcode == null) {
            return;
        }
        boolean exists = productSkuMapper.exists(
                Wrappers.lambdaQuery(ProductSkuEntity.class)
                        .eq(ProductSkuEntity::getBarcode, barcode)
                        .ne(excludedId != null, ProductSkuEntity::getId, excludedId)
        );
        if (exists) {
            throw new BusinessException(
                    "SKU_BARCODE_CONFLICT",
                    "商品条码已存在",
                    HttpStatus.CONFLICT
            );
        }
    }

    private List<SkuSpec> toDomainSpecs(List<SkuSpecRequest> requests) {
        return requests.stream()
                .map(request -> new SkuSpec(request.specName(), request.specValue()))
                .toList();
    }

    private void insertSpecs(Long skuId, List<SkuSpec> specs) {
        for (int index = 0; index < specs.size(); index++) {
            SkuSpec spec = specs.get(index);
            ProductSkuSpecEntity entity = new ProductSkuSpecEntity();
            entity.setId(IdWorker.getId());
            entity.setSkuId(skuId);
            entity.setSpecName(spec.specName());
            entity.setSpecValue(spec.specValue());
            entity.setSort(index + 1);
            productSkuSpecMapper.insert(entity);
        }
    }

    private SkuResponse toResponse(ProductSkuEntity entity) {
        List<ProductSkuSpecEntity> specs = productSkuSpecMapper.selectList(
                Wrappers.lambdaQuery(ProductSkuSpecEntity.class)
                        .eq(ProductSkuSpecEntity::getSkuId, entity.getId())
                        .orderByAsc(ProductSkuSpecEntity::getSort)
        );
        return toResponse(entity, specs);
    }

    private List<SkuResponse> toResponses(List<ProductSkuEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }

        Set<Long> skuIds = entities.stream()
                .map(ProductSkuEntity::getId)
                .collect(Collectors.toSet());
        Map<Long, List<ProductSkuSpecEntity>> specsBySku = productSkuSpecMapper.selectList(
                        Wrappers.lambdaQuery(ProductSkuSpecEntity.class)
                                .in(ProductSkuSpecEntity::getSkuId, skuIds)
                                .orderByAsc(ProductSkuSpecEntity::getSort)
                ).stream()
                .collect(Collectors.groupingBy(ProductSkuSpecEntity::getSkuId));

        return entities.stream()
                .map(entity -> toResponse(entity, specsBySku.getOrDefault(entity.getId(), List.of())))
                .toList();
    }

    private SkuResponse toResponse(ProductSkuEntity entity, List<ProductSkuSpecEntity> specs) {
        List<SkuSpecResponse> specResponses = specs.stream()
                .map(spec -> new SkuSpecResponse(spec.getSpecName(), spec.getSpecValue(), spec.getSort()))
                .toList();
        return new SkuResponse(
                entity.getId(),
                entity.getSpuId(),
                entity.getSkuNo(),
                entity.getSkuName(),
                specResponses,
                entity.getPrice(),
                entity.getMarketPrice(),
                entity.getBarcode(),
                entity.getImageUrl(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getVersion()
        );
    }

    private String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
