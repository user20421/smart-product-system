package com.smart.product.controller.admin.request;

import com.smart.product.domain.enums.SkuStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record SkuUpdateRequest(
        @NotEmpty(message = "SKU规格不能为空")
        @Size(max = 10, message = "SKU规格不能超过10项")
        List<@Valid SkuSpecRequest> specs,

        @NotNull(message = "销售价格不能为空")
        @DecimalMin(value = "0.01", message = "销售价格必须大于0")
        @Digits(integer = 16, fraction = 2, message = "销售价格最多保留2位小数")
        BigDecimal price,

        @DecimalMin(value = "0.01", message = "市场价必须大于0")
        @Digits(integer = 16, fraction = 2, message = "市场价最多保留2位小数")
        BigDecimal marketPrice,

        @Size(max = 32, message = "商品条码不能超过32个字符")
        String barcode,

        @Size(max = 512, message = "SKU图片地址不能超过512个字符")
        String imageUrl,

        @NotNull(message = "SKU状态不能为空")
        SkuStatus status,

        @NotNull(message = "版本号不能为空")
        @Min(value = 0, message = "版本号不能小于0")
        Integer version
) {
}
