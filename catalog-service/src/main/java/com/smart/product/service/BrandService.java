package com.smart.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.smart.common.api.PageResponse;
import com.smart.common.api.PageWindow;
import com.smart.common.exception.BusinessException;
import com.smart.product.controller.admin.request.BrandCreateRequest;
import com.smart.product.controller.admin.request.BrandUpdateRequest;
import com.smart.product.controller.admin.response.BrandResponse;
import com.smart.product.domain.BrandDomainService;
import com.smart.product.domain.enums.BrandStatus;
import com.smart.product.infrastructure.mapper.BrandMapper;
import com.smart.product.infrastructure.po.BrandEntity;
import com.smart.search.service.ReplicaCatalogQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class BrandService {

    private final BrandMapper brandMapper;
    private final BrandDomainService brandDomainService;
    private final PublicCatalogCacheService publicCatalogCacheService;
    private final ReplicaCatalogQueryService replicaCatalogQueryService;

    public BrandService(
            BrandMapper brandMapper,
            BrandDomainService brandDomainService,
            PublicCatalogCacheService publicCatalogCacheService,
            ReplicaCatalogQueryService replicaCatalogQueryService
    ) {
        this.brandMapper = brandMapper;
        this.brandDomainService = brandDomainService;
        this.publicCatalogCacheService = publicCatalogCacheService;
        this.replicaCatalogQueryService = replicaCatalogQueryService;
    }

    @Transactional(rollbackFor = Exception.class)
    public BrandResponse create(BrandCreateRequest request) {
        BrandEntity entity = brandDomainService.createBrand(
                IdWorker.getId(),
                request.name().trim(),
                request.englishName().trim(),
                normalizeOptional(request.logoUrl()),
                request.firstLetter(),
                normalizeOptional(request.description()),
                request.sort(),
                request.status()
        );
        ensureUniqueName(entity.getName(), entity.getEnglishName(), null);
        brandMapper.insert(entity);
        publicCatalogCacheService.evictAfterCommit();
        return BrandResponse.fromEntity(getRequiredEntity(entity.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public BrandResponse update(Long id, BrandUpdateRequest request) {
        BrandEntity entity = getRequiredEntity(id);
        String name = request.name().trim();
        String englishName = request.englishName().trim();
        brandDomainService.validateFirstLetter(englishName, request.firstLetter());
        ensureUniqueName(name, englishName, id);

        entity.setName(name);
        entity.setEnglishName(englishName);
        entity.setLogoUrl(normalizeOptional(request.logoUrl()));
        entity.setFirstLetter(request.firstLetter());
        entity.setDescription(normalizeOptional(request.description()));
        entity.setSort(request.sort());
        entity.setStatus(request.status());
        entity.setVersion(request.version());

        int affectedRows = brandMapper.updateById(entity);
        if (affectedRows == 0) {
            throw new BusinessException(
                    "BRAND_VERSION_CONFLICT",
                    "品牌已被其他用户修改，请刷新后重试",
                    HttpStatus.CONFLICT
            );
        }
        publicCatalogCacheService.evictAfterCommit();
        return BrandResponse.fromEntity(getRequiredEntity(id));
    }

    @Transactional(readOnly = true)
    public BrandResponse getById(Long id) {
        return BrandResponse.fromEntity(getRequiredEntity(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<BrandResponse> getPage(
            long pageNum,
            long pageSize,
            String keyword,
            BrandStatus status
    ) {
        PageWindow.validate(pageNum, pageSize, PageWindow.ADMIN_MAX_RESULTS);
        String normalizedKeyword = normalizeOptional(keyword);
        LambdaQueryWrapper<BrandEntity> query = Wrappers.lambdaQuery(BrandEntity.class)
                .and(normalizedKeyword != null, wrapper -> wrapper
                        .like(BrandEntity::getName, normalizedKeyword)
                        .or()
                        .like(BrandEntity::getEnglishName, normalizedKeyword))
                .eq(status != null, BrandEntity::getStatus, status)
                .orderByAsc(BrandEntity::getSort)
                .orderByAsc(BrandEntity::getId);

        Page<BrandEntity> page = brandMapper.selectPage(new Page<>(pageNum, pageSize), query);
        List<BrandResponse> records = page.getRecords().stream()
                .map(BrandResponse::fromEntity)
                .toList();
        return new PageResponse<>(records, page.getTotal(), page.getCurrent(), page.getSize(), page.getPages());
    }

    @Transactional(readOnly = true)
    public List<BrandResponse> getEnabledBrands() {
        return publicCatalogCacheService.brands(() -> replicaCatalogQueryService.selectEnabledBrands()
                .orElseGet(() -> brandMapper.selectList(
                        Wrappers.lambdaQuery(BrandEntity.class)
                                .eq(BrandEntity::getStatus, BrandStatus.ENABLED)
                                .orderByAsc(BrandEntity::getSort)
                                .orderByAsc(BrandEntity::getId)
                ))
                .stream()
                .map(BrandResponse::fromEntity)
                .toList());
    }

    private BrandEntity getRequiredEntity(Long id) {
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

    private void ensureUniqueName(String name, String englishName, Long excludedId) {
        boolean nameExists = brandMapper.exists(
                Wrappers.lambdaQuery(BrandEntity.class)
                        .eq(BrandEntity::getName, name)
                        .ne(excludedId != null, BrandEntity::getId, excludedId)
        );
        if (nameExists) {
            throw new BusinessException(
                    "BRAND_NAME_CONFLICT",
                    "品牌名称已存在",
                    HttpStatus.CONFLICT
            );
        }

        boolean englishNameExists = brandMapper.exists(
                Wrappers.lambdaQuery(BrandEntity.class)
                        .eq(BrandEntity::getEnglishName, englishName)
                        .ne(excludedId != null, BrandEntity::getId, excludedId)
        );
        if (englishNameExists) {
            throw new BusinessException(
                    "BRAND_ENGLISH_NAME_CONFLICT",
                    "英文品牌名已存在",
                    HttpStatus.CONFLICT
            );
        }
    }

    private String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
