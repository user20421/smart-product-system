package com.smart.product.controller.admin.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SkuSpecRequest(
        @NotBlank(message = "规格名称不能为空")
        @Size(max = 32, message = "规格名称不能超过32个字符")
        String specName,

        @NotBlank(message = "规格值不能为空")
        @Size(max = 64, message = "规格值不能超过64个字符")
        String specValue
) {
}
