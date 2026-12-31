package com.smart.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.api.PageResponse;
import com.smart.common.api.PageWindow;
import com.smart.common.exception.BusinessException;
import com.smart.product.controller.admin.request.ProductCreateRequest;
import com.smart.product.controller.admin.request.ProductUpdateRequest;
import com.smart.product.controller.admin.response.ProductResponse;
import com.smart.product.domain.ProductAdminPageQuery;
import com.smart.product.domain.ProductDomainService;
import com.smart.product.domain.enums.ProductStatus;
import com.smart.product.domain.enums.SkuStatus;
import com.smart.product.infrastructure.mapper.BrandMapper;
import com.smart.product.infrastructure.mapper.CategoryMapper;
import com.smart.product.infrastructure.mapper.ProductSkuMapper;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.po.BrandEntity;
import com.smart.product.infrastructure.po.CategoryEntity;
import com.smart.product.infrastructure.po.ProductSkuEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.search.config.ProductSearchIndexInitializer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProductService {

    private final ProductSpuMapper productSpuMapper;
    private final ProductSkuMapper productSkuMapper;
    private final CategoryMapper categoryMapper;
    private final BrandMapper brandMapper;
    private final ProductDomainService productDomainService;
    private final ProductEventService productEventService;
    private final ObjectProvider<ProductSearchIndexInitializer> productSearchIndexInitializer;

    public ProductService(
            ProductSpuMapper productSpuMapper,
            ProductSkuMapper productSkuMapper,
            CategoryMapper categoryMapper,
            BrandMapper brandMapper,
            ProductDomainService productDomainService,
            ProductEventService productEventService,
            ObjectProvider<ProductSearchIndexInitializer> productSearchIndexInitializer
    ) {
        this.productSpuMapper = productSpuMapper;
        this.productSkuMapper = productSkuMapper;
        this.categoryMapper = categoryMapper;
        this.brandMapper = brandMapper;
        this.productDomainService = productDomainService;
        this.productEventService = productEventService;
        this.productSearchIndexInitializer = productSearchIndexInitializer;
    }

    @Transactional(rollbackFor = Exception.class)
    public ProductResponse create(ProductCreateRequest request) {
        CategoryEntity category = getRequiredCategory(request.categoryId());
        BrandEntity brand = getRequiredBrand(request.brandId());
        Long id = IdWorker.getId();
        String name = request.name().trim();

        ProductSpuEntity entity = productDomainService.createDraft(
                id,
                "SPU" + id,
                category,
                brand,
                name,
                normalizeOptional(request.subTitle()),
                normalizeOptional(request.mainImage()),
                normalizeOptional(request.detailHtml())
        );
        ensureUniqueName(entity.getBrandId(), name, null);
        productSpuMapper.insert(entity);
        productEventService.recordProductUpsert(id);
        return toResponse(getRequiredEntity(id));
    }

    @Transactional(rollbackFor = Exception.class)
    public ProductResponse update(Long id, ProductUpdateRequest request) {
        ProductSpuEntity entity = getRequiredEntity(id);
        productDomainService.validateEditable(entity);

        CategoryEntity category = getRequiredCategory(request.categoryId());
        BrandEntity brand = getRequiredBrand(request.brandId());
        productDomainService.validateReferences(category, brand);

        String name = request.name().trim();
        ensureUniqueName(request.brandId(), name, id);
        entity.setCategoryId(category.getId());
        entity.setBrandId(brand.getId());
        entity.setName(name);
        entity.setSubTitle(normalizeOptional(request.subTitle()));
        entity.setMainImage(normalizeOptional(request.mainImage()));
        entity.setDetailHtml(normalizeOptional(request.detailHtml()));
        entity.setVersion(request.version());

        int affectedRows = productSpuMapper.updateById(entity);
        if (affectedRows == 0) {
            throw new BusinessException(
                    "PRODUCT_VERSION_CONFLICT",
                    "商品已被其他用户修改，请刷新后重试",
                    HttpStatus.CONFLICT
            );
        }
        productEventService.recordProductUpsert(id);
        return toResponse(getRequiredEntity(id));
    }

    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        return toResponse(getRequiredEntity(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> getPage(
            long pageNum,
            long pageSize,
            String keyword,
            Long categoryId,
            Long brandId,
            ProductStatus status
    ) {
        long offset = PageWindow.validate(pageNum, pageSize, PageWindow.ADMIN_MAX_RESULTS);
        ProductAdminPageQuery query = new ProductAdminPageQuery(
                normalizeOptional(keyword), categoryId, brandId, status, offset, pageSize
        );
        List<ProductSpuEntity> records = productSpuMapper.selectAdminPage(query);
        long total = productSpuMapper.countAdminPage(query);
        return new PageResponse<>(
                toResponses(records), total, pageNum, pageSize, (total + pageSize - 1) / pageSize
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public ProductResponse onShelf(Long id, Integer version) {
        ProductSpuEntity entity = getRequiredEntity(id);
        CategoryEntity category = getRequiredCategory(entity.getCategoryId());
        BrandEntity brand = getRequiredBrand(entity.getBrandId());
        productDomainService.validateReferences(category, brand);

        boolean hasEnabledSku = productSkuMapper.exists(
                Wrappers.lambdaQuery(ProductSkuEntity.class)
                        .eq(ProductSkuEntity::getSpuId, id)
                        .eq(ProductSkuEntity::getStatus, SkuStatus.ENABLED)
        );
        productDomainService.validateOnShelf(entity, hasEnabledSku);

        entity.setStatus(ProductStatus.ON_SHELF);
        if (entity.getPublishedAt() == null) {
            entity.setPublishedAt(LocalDateTime.now());
        }
        entity.setVersion(version);
        int affectedRows = productSpuMapper.updateById(entity);
        if (affectedRows == 0) {
            throw new BusinessException(
                    "PRODUCT_VERSION_CONFLICT",
                    "商品已被其他用户修改，请刷新后重试",
                    HttpStatus.CONFLICT
            );
        }
        productEventService.recordProductUpsert(id);
        return toResponse(getRequiredEntity(id));
    }

    @Transactional(rollbackFor = Exception.class)
    public ProductResponse offShelf(Long id, Integer version) {
        ProductSpuEntity entity = getRequiredEntity(id);
        productDomainService.validateOffShelf(entity);

        entity.setStatus(ProductStatus.OFF_SHELF);
        entity.setVersion(version);
        int affectedRows = productSpuMapper.updateById(entity);
        if (affectedRows == 0) {
            throw new BusinessException(
                    "PRODUCT_VERSION_CONFLICT",
                    "商品已被其他用户修改，请刷新后重试",
                    HttpStatus.CONFLICT
            );
        }
        productEventService.recordProductUpsert(id);
        return toResponse(getRequiredEntity(id));
    }

    @Transactional(rollbackFor = Exception.class)
    public int reindexAll() {
        ProductSearchIndexInitializer initializer = productSearchIndexInitializer.getIfAvailable();
        return initializer == null ? 0 : initializer.rebuild();
    }

    private ProductResponse toResponse(ProductSpuEntity entity) {
        CategoryEntity category = categoryMapper.selectById(entity.getCategoryId());
        BrandEntity brand = brandMapper.selectById(entity.getBrandId());
        return ProductResponse.fromEntity(
                entity,
                category == null ? null : category.getName(),
                brand == null ? null : brand.getName()
        );
    }

    private List<ProductResponse> toResponses(List<ProductSpuEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }

        Set<Long> categoryIds = entities.stream()
                .map(ProductSpuEntity::getCategoryId)
                .collect(Collectors.toSet());
        Set<Long> brandIds = entities.stream()
                .map(ProductSpuEntity::getBrandId)
                .collect(Collectors.toSet());
        Map<Long, CategoryEntity> categories = categoryMapper.selectByIds(categoryIds).stream()
                .collect(Collectors.toMap(CategoryEntity::getId, Function.identity()));
        Map<Long, BrandEntity> brands = brandMapper.selectByIds(brandIds).stream()
                .collect(Collectors.toMap(BrandEntity::getId, Function.identity()));

        return entities.stream()
                .map(entity -> ProductResponse.fromEntity(
                        entity,
                        categories.get(entity.getCategoryId()).getName(),
                        brands.get(entity.getBrandId()).getName()
                ))
                .toList();
    }

    private ProductSpuEntity getRequiredEntity(Long id) {
        ProductSpuEntity entity = productSpuMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(
                    "PRODUCT_NOT_FOUND",
                    "商品不存在：" + id,
                    HttpStatus.NOT_FOUND
            );
        }
        return entity;
    }

    private CategoryEntity getRequiredCategory(Long id) {
        CategoryEntity entity = categoryMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(
                    "CATEGORY_NOT_FOUND",
                    "商品分类不存在：" + id,
                    HttpStatus.NOT_FOUND
            );
        }
        return entity;
    }

    private BrandEntity getRequiredBrand(Long id) {
        BrandEntity entity = brandMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(
                    "BRAND_NOT_FOUND",
                    "商品品牌不存在：" + id,
                    HttpStatus.NOT_FOUND
            );
        }
        return entity;
    }

    private void ensureUniqueName(Long brandId, String name, Long excludedId) {
        boolean exists = productSpuMapper.exists(
                Wrappers.lambdaQuery(ProductSpuEntity.class)
                        .eq(ProductSpuEntity::getBrandId, brandId)
                        .eq(ProductSpuEntity::getName, name)
                        .ne(excludedId != null, ProductSpuEntity::getId, excludedId)
        );
        if (exists) {
            throw new BusinessException(
                    "PRODUCT_NAME_CONFLICT",
                    "同一品牌下已存在同名商品",
                    HttpStatus.CONFLICT
            );
        }
    }

    private String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
