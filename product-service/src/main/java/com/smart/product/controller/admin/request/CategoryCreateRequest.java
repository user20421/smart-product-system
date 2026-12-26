package com.smart.product.controller.admin.request;

import com.smart.product.domain.enums.CategoryStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record CategoryCreateRequest(
        @NotNull(message = "父分类ID不能为空")
        @PositiveOrZero(message = "父分类ID必须大于或等于0")
        Long parentId,

        @NotBlank(message = "分类名称不能为空")
        @Size(max = 64, message = "分类名称不能超过64个字符")
        String name,

        @NotNull(message = "排序值不能为空")
        @Min(value = 0, message = "排序值不能小于0")
        @Max(value = 9999, message = "排序值不能大于9999")
        Integer sort,

        @NotNull(message = "分类状态不能为空")
        CategoryStatus status
) {
}
