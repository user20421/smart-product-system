package com.smart.product.domain;

import com.smart.product.common.exception.BusinessException;
import com.smart.product.domain.enums.BrandStatus;
import com.smart.product.domain.enums.CategoryStatus;
import com.smart.product.domain.enums.ProductStatus;
import com.smart.product.infrastructure.po.BrandEntity;
import com.smart.product.infrastructure.po.CategoryEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ProductDomainService {

    public ProductSpuEntity createDraft(
            Long id,
            String spuNo,
            CategoryEntity category,
            BrandEntity brand,
            String name,
            String subTitle,
            String mainImage,
            String detailHtml
    ) {
        validateReferences(category, brand);

        ProductSpuEntity entity = new ProductSpuEntity();
        entity.setId(id);
        entity.setSpuNo(spuNo);
        entity.setCategoryId(category.getId());
        entity.setBrandId(brand.getId());
        entity.setName(name);
        entity.setSubTitle(subTitle);
        entity.setMainImage(mainImage);
        entity.setDetailHtml(detailHtml);
        entity.setStatus(ProductStatus.DRAFT);
        entity.setVersion(0);
        entity.setDeleted(0);
        return entity;
    }

    public void validateReferences(CategoryEntity category, BrandEntity brand) {
        if (category.getLevel() != 3) {
            throw new BusinessException(
                    "PRODUCT_CATEGORY_INVALID",
                    "商品必须关联三级分类",
                    HttpStatus.BAD_REQUEST
            );
        }
        if (category.getStatus() == CategoryStatus.DISABLED) {
            throw new BusinessException(
                    "PRODUCT_CATEGORY_DISABLED",
                    "商品分类已停用，不能创建或修改商品",
                    HttpStatus.CONFLICT
            );
        }
        if (brand.getStatus() == BrandStatus.DISABLED) {
            throw new BusinessException(
                    "PRODUCT_BRAND_DISABLED",
                    "商品品牌已停用，不能创建或修改商品",
                    HttpStatus.CONFLICT
            );
        }
    }

    public void validateEditable(ProductSpuEntity entity) {
        if (entity.getStatus() != ProductStatus.DRAFT) {
            throw new BusinessException(
                    "PRODUCT_NOT_EDITABLE",
                    "当前商品状态不允许直接编辑",
                    HttpStatus.CONFLICT
            );
        }
    }
}
