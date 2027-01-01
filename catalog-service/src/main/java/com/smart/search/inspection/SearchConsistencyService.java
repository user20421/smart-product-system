package com.smart.search.inspection;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.product.domain.enums.ProductStatus;
import com.smart.product.infrastructure.mapper.ProductOutboxMapper;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.po.ProductOutboxEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.search.infrastructure.elasticsearch.ProductSearchRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SearchConsistencyService {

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
            return new SearchConsistencyResponse(backend, mysqlCount, 0, 0, outboxPending);
        }
        long elasticsearchCount = searchRepositoryProvider.getObject().count();
        return new SearchConsistencyResponse(
                backend, mysqlCount, elasticsearchCount, mysqlCount - elasticsearchCount, outboxPending
        );
    }
}
