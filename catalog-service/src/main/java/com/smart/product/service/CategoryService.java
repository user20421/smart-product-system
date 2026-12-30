package com.smart.product.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.exception.BusinessException;
import com.smart.product.controller.admin.request.CategoryCreateRequest;
import com.smart.product.controller.admin.request.CategoryUpdateRequest;
import com.smart.product.controller.admin.response.CategoryResponse;
import com.smart.product.domain.CategoryDomainService;
import com.smart.product.domain.enums.CategoryStatus;
import com.smart.product.infrastructure.mapper.CategoryMapper;
import com.smart.product.infrastructure.po.CategoryEntity;
import com.smart.search.service.ReplicaCatalogQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class CategoryService {

    private final CategoryMapper categoryMapper;
    private final CategoryDomainService categoryDomainService;
    private final PublicCatalogCacheService publicCatalogCacheService;
    private final ReplicaCatalogQueryService replicaCatalogQueryService;

    public CategoryService(
            CategoryMapper categoryMapper,
            CategoryDomainService categoryDomainService,
            PublicCatalogCacheService publicCatalogCacheService,
            ReplicaCatalogQueryService replicaCatalogQueryService
    ) {
        this.categoryMapper = categoryMapper;
        this.categoryDomainService = categoryDomainService;
        this.publicCatalogCacheService = publicCatalogCacheService;
        this.replicaCatalogQueryService = replicaCatalogQueryService;
    }

    @Transactional(rollbackFor = Exception.class)
    public CategoryResponse create(CategoryCreateRequest request) {
        CategoryEntity parent = findParent(request.parentId());
        String name = request.name().trim();
        ensureUniqueName(request.parentId(), name, null);

        CategoryEntity entity = categoryDomainService.createCategory(
                IdWorker.getId(), parent, name, request.sort(), request.status()
        );
        categoryMapper.insert(entity);
        publicCatalogCacheService.evictAfterCommit();
        return CategoryResponse.fromEntity(getRequiredEntity(entity.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public CategoryResponse update(Long id, CategoryUpdateRequest request) {
        CategoryEntity entity = getRequiredEntity(id);
        CategoryEntity parent = findParent(entity.getParentId());
        String name = request.name().trim();
        ensureUniqueName(entity.getParentId(), name, id);

        boolean hasEnabledChildren = request.status() == CategoryStatus.DISABLED && categoryMapper.exists(
                Wrappers.lambdaQuery(CategoryEntity.class)
                        .eq(CategoryEntity::getParentId, id)
                        .eq(CategoryEntity::getStatus, CategoryStatus.ENABLED)
        );
        categoryDomainService.validateStatusChange(request.status(), hasEnabledChildren, parent);

        entity.setName(name);
        entity.setSort(request.sort());
        entity.setStatus(request.status());
        entity.setVersion(request.version());
        int affectedRows = categoryMapper.updateById(entity);
        if (affectedRows == 0) {
            throw new BusinessException(
                    "CATEGORY_VERSION_CONFLICT",
                    "分类已被其他用户修改，请刷新后重试",
                    HttpStatus.CONFLICT
            );
        }
        publicCatalogCacheService.evictAfterCommit();
        return CategoryResponse.fromEntity(getRequiredEntity(id));
    }

    @Transactional(readOnly = true)
    public CategoryResponse getById(Long id) {
        return CategoryResponse.fromEntity(getRequiredEntity(id));
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> getTree() {
        List<CategoryEntity> entities = categoryMapper.selectList(
                Wrappers.lambdaQuery(CategoryEntity.class)
                        .orderByAsc(CategoryEntity::getSort)
                        .orderByAsc(CategoryEntity::getId)
        );
        Map<Long, List<CategoryEntity>> childrenByParent = entities.stream()
                .collect(Collectors.groupingBy(
                        CategoryEntity::getParentId,
                        LinkedHashMap::new,
                        Collectors.toList()
                ));
        return buildTree(CategoryDomainService.ROOT_PARENT_ID, childrenByParent);
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> getEnabledTree() {
        return publicCatalogCacheService.categories(this::loadEnabledTree);
    }

    private List<CategoryResponse> loadEnabledTree() {
        List<CategoryEntity> entities = replicaCatalogQueryService.selectEnabledCategories()
                .orElseGet(() -> categoryMapper.selectList(
                        Wrappers.lambdaQuery(CategoryEntity.class)
                                .eq(CategoryEntity::getStatus, CategoryStatus.ENABLED)
                                .orderByAsc(CategoryEntity::getSort)
                                .orderByAsc(CategoryEntity::getId)
                ));
        Map<Long, List<CategoryEntity>> childrenByParent = entities.stream()
                .collect(Collectors.groupingBy(
                        CategoryEntity::getParentId,
                        LinkedHashMap::new,
                        Collectors.toList()
                ));
        return buildTree(CategoryDomainService.ROOT_PARENT_ID, childrenByParent);
    }

    private List<CategoryResponse> buildTree(
            Long parentId,
            Map<Long, List<CategoryEntity>> childrenByParent
    ) {
        return childrenByParent.getOrDefault(parentId, List.of()).stream()
                .map(entity -> CategoryResponse.fromEntity(
                        entity,
                        buildTree(entity.getId(), childrenByParent)
                ))
                .toList();
    }

    private CategoryEntity findParent(Long parentId) {
        return parentId == CategoryDomainService.ROOT_PARENT_ID ? null : getRequiredEntity(parentId);
    }

    private CategoryEntity getRequiredEntity(Long id) {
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

    private void ensureUniqueName(Long parentId, String name, Long excludedId) {
        boolean exists = categoryMapper.exists(
                Wrappers.lambdaQuery(CategoryEntity.class)
                        .eq(CategoryEntity::getParentId, parentId)
                        .eq(CategoryEntity::getName, name)
                        .ne(excludedId != null, CategoryEntity::getId, excludedId)
        );
        if (exists) {
            throw new BusinessException(
                    "CATEGORY_NAME_CONFLICT",
                    "同一父分类下已存在同名分类",
                    HttpStatus.CONFLICT
            );
        }
    }
}
