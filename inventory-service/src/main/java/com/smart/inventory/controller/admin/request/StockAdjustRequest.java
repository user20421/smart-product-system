package com.smart.inventory.controller.admin.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record StockAdjustRequest(
        @NotNull(message = "仓库ID不能为空")
        @Positive(message = "仓库ID必须大于0")
        Long warehouseId,

        @NotNull(message = "SKU ID不能为空")
        @Positive(message = "SKU ID必须大于0")
        Long skuId,

        @NotNull(message = "库存数量不能为空")
        @Min(value = 1, message = "库存数量必须大于0")
        @Max(value = 1000000, message = "单次库存调整不能超过1000000")
        Long quantity,

        @NotBlank(message = "请求编号不能为空")
        @Size(max = 64, message = "请求编号不能超过64个字符")
        String requestNo,

        @Size(max = 255, message = "备注不能超过255个字符")
        String remark
) {
}
