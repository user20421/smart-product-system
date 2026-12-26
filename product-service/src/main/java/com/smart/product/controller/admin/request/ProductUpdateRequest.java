package com.smart.product.controller.admin.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ProductUpdateRequest(
        @NotNull(message = "分类ID不能为空")
        @Positive(message = "分类ID必须大于0")
        Long categoryId,

        @NotNull(message = "品牌ID不能为空")
        @Positive(message = "品牌ID必须大于0")
        Long brandId,

        @NotBlank(message = "商品名称不能为空")
        @Size(max = 128, message = "商品名称不能超过128个字符")
        String name,

        @Size(max = 255, message = "商品副标题不能超过255个字符")
        String subTitle,

        @Size(max = 512, message = "商品主图地址不能超过512个字符")
        String mainImage,

        @Size(max = 65535, message = "商品详情内容过长")
        String detailHtml,

        @NotNull(message = "版本号不能为空")
        @Min(value = 0, message = "版本号不能小于0")
        Integer version
) {
}
