package com.smart.search.service;

import com.smart.common.api.CursorPageResponse;
import com.smart.common.api.PageResponse;
import com.smart.common.api.PageWindow;
import com.smart.common.api.SortCursor;
import com.smart.common.exception.BusinessException;
import com.smart.search.controller.response.ProductSearchResponse;
import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;
import com.smart.search.infrastructure.elasticsearch.ProductSearchRepository;
import com.smart.search.infrastructure.elasticsearch.ProductSkuDocument;
import com.smart.search.infrastructure.elasticsearch.ProductSpecDocument;
import com.smart.search.infrastructure.messaging.ProductEventMessage;
import co.elastic.clients.elasticsearch._types.query_dsl.ChildScoreMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch._types.query_dsl.QueryBuilders;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.elasticsearch.VersionConflictException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.client.elc.NativeQueryBuilder;
import org.springframework.http.HttpStatus;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Service
@ConditionalOnProperty(name = "search.backend", havingValue = "elasticsearch")
public class ElasticsearchProductSearchService implements ProductSearchService {

    private static final Logger log = LoggerFactory.getLogger(ElasticsearchProductSearchService.class);

    private final ProductSearchRepository productSearchRepository;
    private final ElasticsearchOperations elasticsearchOperations;

    public ElasticsearchProductSearchService(
            ProductSearchRepository productSearchRepository,
            ElasticsearchOperations elasticsearchOperations
    ) {
        this.productSearchRepository = productSearchRepository;
        this.elasticsearchOperations = elasticsearchOperations;
    }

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
        PageWindow.validate(pageNum, pageSize, PageWindow.PUBLIC_MAX_RESULTS);
        NativeQuery query = buildQuery(keyword, categoryId, brandId, minPrice, maxPrice, specName, specValue)
                .withPageable(PageRequest.of((int) pageNum - 1, (int) pageSize))
                .build();
        SearchHits<ProductSearchDocument> hits = elasticsearchOperations.search(query, ProductSearchDocument.class);
        List<ProductSearchResponse> records = hits.getSearchHits().stream()
                .map(SearchHit::getContent)
                .map(ProductSearchResponse::fromDocument)
                .toList();
        long total = hits.getTotalHits();
        long pages = (total + pageSize - 1) / pageSize;
        return new PageResponse<>(records, total, pageNum, pageSize, pages);
    }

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
        String context = ProductSearchCursor.context(
                normalize(keyword), categoryId, brandId, minPrice, maxPrice, normalize(specName), normalize(specValue)
        );
        SortCursor cursor = ProductSearchCursor.decode(encodedCursor, context);
        NativeQueryBuilder builder = buildQuery(keyword, categoryId, brandId, minPrice, maxPrice, specName, specValue)
                .withPageable(PageRequest.of(0, (int) pageSize + 1));
        if (cursor != null) {
            try {
                builder.withSearchAfter(List.of(Long.valueOf(cursor.sortValue()), cursor.id()));
            } catch (NumberFormatException exception) {
                throw SortCursor.invalid();
            }
        }
        SearchHits<ProductSearchDocument> hits = elasticsearchOperations.search(builder.build(), ProductSearchDocument.class);
        List<SearchHit<ProductSearchDocument>> searchHits = hits.getSearchHits();
        boolean hasMore = searchHits.size() > pageSize;
        List<SearchHit<ProductSearchDocument>> pageHits = hasMore ? searchHits.subList(0, (int) pageSize) : searchHits;
        List<ProductSearchResponse> records = pageHits.stream()
                .map(SearchHit::getContent)
                .map(ProductSearchResponse::fromDocument)
                .toList();
        String nextCursor = null;
        if (hasMore && !pageHits.isEmpty()) {
            SearchHit<ProductSearchDocument> lastHit = pageHits.getLast();
            nextCursor = new SortCursor(
                    context,
                    String.valueOf(lastHit.getSortValues().getFirst()),
                    lastHit.getContent().getId()
            ).encode();
        }
        return new CursorPageResponse<>(records, nextCursor, hasMore);
    }

    private NativeQueryBuilder buildQuery(
            String keyword,
            Long categoryId,
            Long brandId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String specName,
            String specValue
    ) {
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BusinessException("SEARCH_PRICE_INVALID", "最低价格不能高于最高价格", HttpStatus.BAD_REQUEST);
        }
        String normalizedKeyword = normalize(keyword);
        String normalizedSpecName = normalize(specName);
        String normalizedSpecValue = normalize(specValue);
        if ((normalizedSpecName != null) != (normalizedSpecValue != null)) {
            throw new BusinessException(
                    "SEARCH_SPEC_INVALID",
                    "规格名称和规格值必须同时提供",
                    HttpStatus.BAD_REQUEST
            );
        }

        List<Query> mustQueries = new java.util.ArrayList<>();
        List<Query> filterQueries = new java.util.ArrayList<>();
        mustQueries.add(QueryBuilders.term(query -> query.field("status").value("ON_SHELF")));
        if (normalizedKeyword != null) {
            mustQueries.add(QueryBuilders.multiMatch(query -> query
                    .query(normalizedKeyword)
                    .fields("name", "subTitle", "spuNo")));
        }
        if (categoryId != null) {
            filterQueries.add(QueryBuilders.term(query -> query.field("categoryPath").value(categoryId)));
        }
        if (brandId != null) {
            filterQueries.add(QueryBuilders.term(query -> query.field("brandId").value(brandId)));
        }
        if (minPrice != null || maxPrice != null) {
            Query priceRange = QueryBuilders.range(range -> range.number(number -> {
                var numberQuery = number.field("skus.price");
                if (minPrice != null) {
                    numberQuery.gte(minPrice.doubleValue());
                }
                if (maxPrice != null) {
                    numberQuery.lte(maxPrice.doubleValue());
                }
                return numberQuery;
            }));
            mustQueries.add(QueryBuilders.nested(query -> query
                    .path("skus")
                    .query(priceRange)
                    .scoreMode(ChildScoreMode.Avg)));
        }
        if (normalizedSpecName != null) {
            Query specQuery = QueryBuilders.bool(builder -> builder
                    .must(QueryBuilders.term(query -> query
                            .field("skus.specs.name").value(normalizedSpecName)))
                    .must(QueryBuilders.term(query -> query
                            .field("skus.specs.value").value(normalizedSpecValue))));
            mustQueries.add(QueryBuilders.nested(query -> query
                    .path("skus.specs")
                    .query(specQuery)
                    .scoreMode(ChildScoreMode.Avg)));
        }

        return NativeQuery.builder()
                .withQuery(QueryBuilders.bool(builder -> builder.must(mustQueries).filter(filterQueries)))
                .withSort(Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by(Sort.Direction.DESC, "id")));
    }

    private String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    public void upsert(ProductEventMessage.ProductPayload product) {
        List<ProductSkuDocument> enabledSkus = product.skus().stream()
                .filter(sku -> "ENABLED".equals(sku.status()))
                .map(this::toSkuDocument)
                .toList();
        if (enabledSkus.isEmpty()) {
            delete(product.id(), product.updatedAt());
            return;
        }

        BigDecimal minPrice = enabledSkus.stream()
                .map(ProductSkuDocument::getPrice)
                .min(BigDecimal::compareTo)
                .orElseThrow();
        BigDecimal maxPrice = enabledSkus.stream()
                .map(ProductSkuDocument::getPrice)
                .max(BigDecimal::compareTo)
                .orElseThrow();

        ProductSearchDocument document = new ProductSearchDocument();
        document.setId(product.id());
        document.setSpuNo(product.spuNo());
        document.setName(product.name());
        document.setSubTitle(product.subTitle());
        document.setMainImage(product.mainImage());
        document.setCategoryId(product.categoryId());
        document.setCategoryName(product.categoryName());
        document.setCategoryPath(product.categoryPath());
        document.setBrandId(product.brandId());
        document.setBrandName(product.brandName());
        document.setStatus(product.status());
        document.setMinPrice(minPrice);
        document.setMaxPrice(maxPrice);
        document.setPublishedAt(product.publishedAt());
        document.setUpdatedAt(product.updatedAt());
        document.setSkus(enabledSkus);
        document.setVersion(eventVersion(product.updatedAt()));
        try {
            productSearchRepository.save(document);
        } catch (RuntimeException exception) {
            if (!isVersionConflict(exception)) {
                throw exception;
            }
            if (productSearchRepository.findById(product.id()).isEmpty()) {
                document.setVersion(document.getVersion() + 1);
                productSearchRepository.save(document);
            } else {
                log.debug("忽略商品 {} 的旧版本搜索事件", product.id());
            }
        }
    }

    public ProductSearchResponse getById(Long productId) {
        ProductSearchDocument document = productSearchRepository.findById(productId)
                .orElseThrow(() -> new BusinessException(
                        "PRODUCT_NOT_FOUND",
                        "商品不存在或已下架",
                        HttpStatus.NOT_FOUND
                ));
        if (!"ON_SHELF".equals(document.getStatus())) {
            throw new BusinessException("PRODUCT_NOT_FOUND", "商品不存在或已下架", HttpStatus.NOT_FOUND);
        }
        return ProductSearchResponse.fromDocument(document);
    }

    public void delete(Long productId, Instant eventTime) {
        productSearchRepository.findById(productId).ifPresent(document -> {
            if (document.getUpdatedAt() != null && document.getUpdatedAt().isAfter(eventTime)) {
                return;
            }
            try {
                productSearchRepository.delete(document);
            } catch (RuntimeException exception) {
                if (!isVersionConflict(exception)) {
                    throw exception;
                }
                log.debug("忽略商品 {} 的旧版本删除事件", productId);
            }
        });
    }

    private long eventVersion(Instant eventTime) {
        return eventTime.getEpochSecond() * 1_000_000L + eventTime.getNano() / 1_000;
    }

    private boolean isVersionConflict(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof OptimisticLockingFailureException
                    || current instanceof VersionConflictException
                    || "org.elasticsearch.index.engine.VersionConflictEngineException".equals(current.getClass().getName())) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private ProductSkuDocument toSkuDocument(ProductEventMessage.SkuPayload sku) {
        ProductSkuDocument document = new ProductSkuDocument();
        document.setId(sku.id());
        document.setSkuNo(sku.skuNo());
        document.setSkuName(sku.skuName());
        document.setPrice(sku.price());
        document.setMarketPrice(sku.marketPrice());
        document.setBarcode(sku.barcode());
        document.setImageUrl(sku.imageUrl());
        document.setStatus(sku.status());
        document.setSpecs(sku.specs().stream()
                .map(spec -> {
                    ProductSpecDocument specDocument = new ProductSpecDocument();
                    specDocument.setName(spec.name());
                    specDocument.setValue(spec.value());
                    return specDocument;
                })
                .toList());
        return document;
    }
}
