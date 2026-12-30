package com.smart.search.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.api.CursorPageResponse;
import com.smart.common.api.PageResponse;
import com.smart.common.api.PageWindow;
import com.smart.common.api.SortCursor;
import com.smart.common.exception.BusinessException;
import com.smart.product.domain.enums.ProductStatus;
import com.smart.product.domain.enums.SkuStatus;
import com.smart.product.infrastructure.mapper.ProductSkuMapper;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.po.ProductSkuEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.product.service.ProductPayloadFactory;
import com.smart.search.controller.response.ProductSearchResponse;
import com.smart.search.domain.StorefrontProductQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

@Service
@ConditionalOnProperty(name = "search.backend", havingValue = "mysql", matchIfMissing = true)
public class MySqlProductSearchService implements ProductSearchService {

    private final ProductSpuMapper productSpuMapper;
    private final ProductSkuMapper productSkuMapper;
    private final ProductPayloadFactory productPayloadFactory;
    private final ProductSearchCountService productSearchCountService;
    private final ReplicaCatalogQueryService replicaCatalogQueryService;

    public MySqlProductSearchService(
            ProductSpuMapper productSpuMapper,
            ProductSkuMapper productSkuMapper,
            ProductPayloadFactory productPayloadFactory,
            ProductSearchCountService productSearchCountService,
            ReplicaCatalogQueryService replicaCatalogQueryService
    ) {
        this.productSpuMapper = productSpuMapper;
        this.productSkuMapper = productSkuMapper;
        this.productPayloadFactory = productPayloadFactory;
        this.productSearchCountService = productSearchCountService;
        this.replicaCatalogQueryService = replicaCatalogQueryService;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ProductSearchResponse> search(
            long pageNum,
            long pageSize,
            String keyword,
            Long categoryId,
            Long brandId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String specName,
            String specValue
    ) {
        validateFilters(minPrice, maxPrice, specName, specValue);
        long offset = PageWindow.validate(pageNum, pageSize, PageWindow.PUBLIC_MAX_RESULTS);
        StorefrontProductQuery query = new StorefrontProductQuery(
                normalize(keyword),
                categoryId,
                brandId,
                minPrice,
                maxPrice,
                normalize(specName),
                normalize(specValue),
                offset,
                pageSize,
                null,
                null
        );
        long total = replicaCatalogQueryService.countStorefront(query)
                .orElseGet(() -> productSearchCountService.count(query, () -> productSpuMapper.countStorefront(query)));
        List<ProductSpuEntity> entities = replicaCatalogQueryService.selectStorefrontPage(query)
                .orElseGet(() -> productSpuMapper.selectStorefrontPage(query));
        List<ProductSearchResponse> records = total == 0
                ? List.of()
                : productPayloadFactory.getProducts(entities).stream()
                        .map(ProductSearchResponse::fromPayload)
                        .toList();
        long pages = pageSize == 0 ? 0 : (total + pageSize - 1) / pageSize;
        return new PageResponse<>(records, total, pageNum, pageSize, pages);
    }

    @Override
    @Transactional(readOnly = true)
    public CursorPageResponse<ProductSearchResponse> searchAfter(
            long pageSize,
            String encodedCursor,
            String keyword,
            Long categoryId,
            Long brandId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String specName,
            String specValue
    ) {
        PageWindow.validate(1, pageSize, PageWindow.PUBLIC_MAX_RESULTS);
        validateFilters(minPrice, maxPrice, specName, specValue);
        String normalizedKeyword = normalize(keyword);
        String normalizedSpecName = normalize(specName);
        String normalizedSpecValue = normalize(specValue);
        String context = ProductSearchCursor.context(
                normalizedKeyword, categoryId, brandId, minPrice, maxPrice, normalizedSpecName, normalizedSpecValue
        );
        SortCursor cursor = ProductSearchCursor.decode(encodedCursor, context);
        if (cursor != null) {
            try {
                LocalDateTime.parse(cursor.sortValue());
            } catch (DateTimeParseException exception) {
                throw SortCursor.invalid();
            }
        }
        StorefrontProductQuery query = new StorefrontProductQuery(
                normalizedKeyword,
                categoryId,
                brandId,
                minPrice,
                maxPrice,
                normalizedSpecName,
                normalizedSpecValue,
                0,
                pageSize + 1,
                cursor == null ? null : cursor.sortValue(),
                cursor == null ? null : cursor.id()
        );
        List<ProductSpuEntity> entities = replicaCatalogQueryService.selectStorefrontPage(query)
                .orElseGet(() -> productSpuMapper.selectStorefrontPage(query));
        boolean hasMore = entities.size() > pageSize;
        List<ProductSpuEntity> pageEntities = hasMore ? entities.subList(0, (int) pageSize) : entities;
        List<ProductSearchResponse> records = productPayloadFactory.getProducts(pageEntities).stream()
                .map(ProductSearchResponse::fromPayload)
                .toList();
        String nextCursor = hasMore && !pageEntities.isEmpty()
                ? new SortCursor(context, pageEntities.getLast().getUpdatedAt().toString(), pageEntities.getLast().getId()).encode()
                : null;
        return new CursorPageResponse<>(records, nextCursor, hasMore);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductSearchResponse getById(Long productId) {
        ProductSpuEntity entity = productSpuMapper.selectById(productId);
        boolean hasEnabledSku = entity != null && productSkuMapper.exists(
                Wrappers.lambdaQuery(ProductSkuEntity.class)
                        .eq(ProductSkuEntity::getSpuId, productId)
                        .eq(ProductSkuEntity::getStatus, SkuStatus.ENABLED)
        );
        if (entity == null || entity.getStatus() != ProductStatus.ON_SHELF || !hasEnabledSku) {
            throw new BusinessException("PRODUCT_NOT_FOUND", "商品不存在或已下架", HttpStatus.NOT_FOUND);
        }
        return ProductSearchResponse.fromPayload(productPayloadFactory.getProduct(productId));
    }

    private void validateFilters(BigDecimal minPrice, BigDecimal maxPrice, String specName, String specValue) {
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BusinessException("SEARCH_PRICE_INVALID", "最低价格不能高于最高价格", HttpStatus.BAD_REQUEST);
        }
        boolean hasSpecName = StringUtils.hasText(specName);
        boolean hasSpecValue = StringUtils.hasText(specValue);
        if (hasSpecName != hasSpecValue) {
            throw new BusinessException(
                    "SEARCH_SPEC_INVALID",
                    "规格名称和规格值必须同时提供",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    private String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
