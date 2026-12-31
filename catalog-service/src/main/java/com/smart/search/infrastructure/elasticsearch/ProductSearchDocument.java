package com.smart.search.infrastructure.elasticsearch;

import lombok.Data;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Setting;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;
import org.springframework.data.elasticsearch.annotations.DateFormat;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@Document(indexName = "#{@environment.getProperty('search.index-name') ?: 'products'}", versionType = Document.VersionType.EXTERNAL_GTE)
@Setting(shards = 1, replicas = 0)
public class ProductSearchDocument {

    @Id
    private Long id;

    @Version
    private Long version;

    @Field(type = FieldType.Keyword)
    private String spuNo;

    @Field(type = FieldType.Text)
    private String name;

    @Field(type = FieldType.Text)
    private String subTitle;

    @Field(type = FieldType.Keyword, index = false)
    private String mainImage;

    @Field(type = FieldType.Long)
    private Long categoryId;

    @Field(type = FieldType.Keyword)
    private String categoryName;

    @Field(type = FieldType.Long)
    private List<Long> categoryPath;

    @Field(type = FieldType.Long)
    private Long brandId;

    @Field(type = FieldType.Keyword)
    private String brandName;

    @Field(type = FieldType.Keyword)
    private String status;

    @Field(type = FieldType.Scaled_Float, scalingFactor = 100)
    private BigDecimal minPrice;

    @Field(type = FieldType.Scaled_Float, scalingFactor = 100)
    private BigDecimal maxPrice;

    @Field(type = FieldType.Date, format = DateFormat.date_optional_time)
    private Instant publishedAt;

    @Field(type = FieldType.Date, format = DateFormat.date_optional_time)
    private Instant updatedAt;

    @Field(type = FieldType.Nested)
    private List<ProductSkuDocument> skus;
}
