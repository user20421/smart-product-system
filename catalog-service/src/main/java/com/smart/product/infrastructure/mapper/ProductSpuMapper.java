package com.smart.product.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.product.domain.ProductAdminPageQuery;
import com.smart.search.domain.StorefrontProductQuery;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface ProductSpuMapper extends BaseMapper<ProductSpuEntity> {

    List<ProductSpuEntity> selectStorefrontPage(@Param("query") StorefrontProductQuery query);

    long countStorefront(@Param("query") StorefrontProductQuery query);

    List<ProductSpuEntity> selectAdminPage(@Param("query") ProductAdminPageQuery query);

    long countAdminPage(@Param("query") ProductAdminPageQuery query);

    List<ProductSpuEntity> selectPromotionCandidates(
            @Param("startAt") String startAt,
            @Param("seed") String seed,
            @Param("limit") int limit
    );
}
