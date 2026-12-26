package com.smart.product.domain;

import com.smart.product.common.exception.BusinessException;
import com.smart.product.domain.enums.CategoryStatus;
import com.smart.product.infrastructure.po.CategoryEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class CategoryDomainService {

    public static final long ROOT_PARENT_ID = 0L;
    private static final int MAX_LEVEL = 3;

    public CategoryEntity createCategory(
            Long id,
            CategoryEntity parent,
            String name,
            Integer sort,
            CategoryStatus status
    ) {
        validateParent(parent);

        CategoryEntity entity = new CategoryEntity();
        entity.setId(id);
        entity.setParentId(parent == null ? ROOT_PARENT_ID : parent.getId());
        entity.setName(name);
        entity.setLevel(parent == null ? 1 : parent.getLevel() + 1);
        entity.setPath(parent == null ? "/" + id + "/" : parent.getPath() + id + "/");
        entity.setSort(sort);
        entity.setStatus(status);
        entity.setVersion(0);
        entity.setDeleted(0);
        return entity;
    }

    public void validateStatusChange(
            CategoryStatus targetStatus,
            boolean hasEnabledChildren,
            CategoryEntity parent
    ) {
        if (targetStatus == CategoryStatus.DISABLED && hasEnabledChildren) {
            throw new BusinessException(
                    "CATEGORY_HAS_ENABLED_CHILDREN",
                    "请先停用该分类下的启用子分类",
                    HttpStatus.CONFLICT
            );
        }
        if (targetStatus == CategoryStatus.ENABLED
                && parent != null
                && parent.getStatus() == CategoryStatus.DISABLED) {
            throw new BusinessException(
                    "PARENT_CATEGORY_DISABLED",
                    "父分类已停用，不能启用当前分类",
                    HttpStatus.CONFLICT
            );
        }
    }

    private void validateParent(CategoryEntity parent) {
        if (parent == null) {
            return;
        }
        if (parent.getLevel() >= MAX_LEVEL) {
            throw new BusinessException(
                    "CATEGORY_LEVEL_LIMIT",
                    "商品分类最多支持三级",
                    HttpStatus.BAD_REQUEST
            );
        }
        if (parent.getStatus() == CategoryStatus.DISABLED) {
            throw new BusinessException(
                    "PARENT_CATEGORY_DISABLED",
                    "不能在已停用的分类下新增子分类",
                    HttpStatus.CONFLICT
            );
        }
    }
}
