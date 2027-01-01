package com.smart.search.inspection;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.product.domain.enums.ProductStatus;
import com.smart.product.infrastructure.mapper.ProductOutboxMapper;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.po.ProductOutboxEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;
import com.smart.search.infrastructure.elasticsearch.ProductSearchRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class SearchConsistencyService {

    private static final int SAMPLE_SIZE = 5;

    private final ProductSpuMapper productSpuMapper;
    private final ProductOutboxMapper productOutboxMapper;
    private final ObjectProvider<ProductSearchRepository> searchRepositoryProvider;
    private final Environment environment;

    public SearchConsistencyService(
            ProductSpuMapper productSpuMapper,
            ProductOutboxMapper productOutboxMapper,
            ObjectProvider<ProductSearchRepository> searchRepositoryProvider,
            Environment environment
    ) {
        this.productSpuMapper = productSpuMapper;
        this.productOutboxMapper = productOutboxMapper;
        this.searchRepositoryProvider = searchRepositoryProvider;
        this.environment = environment;
    }

    @Transactional(readOnly = true)
    public SearchConsistencyResponse inspect() {
        String backend = environment.getProperty("search.backend", "elasticsearch");
        long mysqlCount = productSpuMapper.selectCount(
                Wrappers.lambdaQuery(ProductSpuEntity.class).eq(ProductSpuEntity::getStatus, ProductStatus.ON_SHELF)
        );
        long outboxPending = productOutboxMapper.selectCount(
                Wrappers.lambdaQuery(ProductOutboxEntity.class)
                        .in(ProductOutboxEntity::getStatus, "PENDING", "RETRY")
        );
        if (!"elasticsearch".equals(backend)) {
            return new SearchConsistencyResponse(backend, mysqlCount, 0, 0, outboxPending, 0, 0, List.of());
        }
        ProductSearchRepository searchRepository = searchRepositoryProvider.getObject();
        long elasticsearchCount = searchRepository.count();
        List<ProductSpuEntity> samples = productSpuMapper.selectList(
                Wrappers.lambdaQuery(ProductSpuEntity.class)
                        .eq(ProductSpuEntity::getStatus, ProductStatus.ON_SHELF)
                        .orderByDesc(ProductSpuEntity::getUpdatedAt)
                        .orderByDesc(ProductSpuEntity::getId)
                        .last("LIMIT " + SAMPLE_SIZE)
        );
        List<SearchMismatchResponse> mismatches = new ArrayList<>();
        for (ProductSpuEntity product : samples) {
            Optional<ProductSearchDocument> document = searchRepository.findById(product.getId());
            if (document.isEmpty()) {
                mismatches.add(mismatch(product, null, "MISSING"));
            } else if (!matches(product, document.get())) {
                mismatches.add(mismatch(product, document.get(), "CONTENT_OR_VERSION_MISMATCH"));
            }
        }
        return new SearchConsistencyResponse(
                backend,
                mysqlCount,
                elasticsearchCount,
                mysqlCount - elasticsearchCount,
                outboxPending,
                samples.size(),
                mismatches.size(),
                mismatches
        );
    }

    private boolean matches(ProductSpuEntity product, ProductSearchDocument document) {
        return Objects.equals(product.getSpuNo(), document.getSpuNo())
                && Objects.equals(product.getName(), document.getName())
                && Objects.equals(product.getStatus().getCode(), document.getStatus())
                && sameInstant(toInstant(product.getUpdatedAt()), document.getUpdatedAt());
    }

    private SearchMismatchResponse mismatch(ProductSpuEntity product, ProductSearchDocument document, String reason) {
        Instant mysqlUpdatedAt = toInstant(product.getUpdatedAt());
        Instant elasticsearchUpdatedAt = document == null ? null : document.getUpdatedAt();
        return new SearchMismatchResponse(
                product.getId(),
                reason,
                mysqlUpdatedAt == null ? "" : mysqlUpdatedAt.toString(),
                elasticsearchUpdatedAt == null ? "" : elasticsearchUpdatedAt.toString()
        );
    }

    private boolean sameInstant(Instant mysql, Instant elasticsearch) {
        if (mysql == null || elasticsearch == null) {
            return mysql == null && elasticsearch == null;
        }
        return mysql.truncatedTo(ChronoUnit.MILLIS).equals(elasticsearch.truncatedTo(ChronoUnit.MILLIS));
    }

    private Instant toInstant(LocalDateTime value) {
        return value == null ? null : value.atZone(ZoneId.systemDefault()).toInstant();
    }
}
