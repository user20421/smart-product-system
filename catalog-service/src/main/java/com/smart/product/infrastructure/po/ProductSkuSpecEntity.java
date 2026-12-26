package com.smart.product.infrastructure.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("product_sku_spec")
public class ProductSkuSpecEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long skuId;

    private String specName;

    private String specValue;

    private Integer sort;
}
