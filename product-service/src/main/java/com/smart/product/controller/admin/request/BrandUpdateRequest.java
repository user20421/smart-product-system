package com.smart.product.controller.admin.request;

import com.smart.product.domain.enums.BrandStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BrandUpdateRequest(
        @NotBlank(message = "品牌名称不能为空")
        @Size(max = 64, message = "品牌名称不能超过64个字符")
        String name,

        @NotBlank(message = "英文品牌名不能为空")
        @Size(max = 100, message = "英文品牌名不能超过100个字符")
        @Pattern(regexp = "^[A-Za-z][A-Za-z0-9&.' -]*$", message = "英文品牌名格式不正确")
        String englishName,

        @Size(max = 512, message = "Logo地址不能超过512个字符")
        String logoUrl,

        @NotBlank(message = "品牌首字母不能为空")
        @Pattern(regexp = "^[A-Z]$", message = "品牌首字母必须是一个大写英文字母")
        String firstLetter,

        @Size(max = 500, message = "品牌描述不能超过500个字符")
        String description,

        @NotNull(message = "排序值不能为空")
        @Min(value = 0, message = "排序值不能小于0")
        @Max(value = 9999, message = "排序值不能大于9999")
        Integer sort,

        @NotNull(message = "品牌状态不能为空")
        BrandStatus status,

        @NotNull(message = "版本号不能为空")
        @Min(value = 0, message = "版本号不能小于0")
        Integer version
) {
}
