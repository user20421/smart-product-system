package com.smart.search.infrastructure.elasticsearch;

import lombok.Data;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

import java.math.BigDecimal;
import java.util.List;

@Data
public class ProductSkuDocument {

    @Field(type = FieldType.Long)
    private Long id;

    @Field(type = FieldType.Keyword)
    private String skuNo;

    @Field(type = FieldType.Text)
    private String skuName;

    @Field(type = FieldType.Scaled_Float, scalingFactor = 100)
    private BigDecimal price;

    @Field(type = FieldType.Scaled_Float, scalingFactor = 100)
    private BigDecimal marketPrice;

    @Field(type = FieldType.Keyword)
    private String barcode;

    @Field(type = FieldType.Keyword, index = false)
    private String imageUrl;

    @Field(type = FieldType.Keyword)
    private String status;

    @Field(type = FieldType.Nested)
    private List<ProductSpecDocument> specs;
}
