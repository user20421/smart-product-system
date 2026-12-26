package com.smart.product.infrastructure.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.smart.product.domain.enums.ProductStatus;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("product_spu")
public class ProductSpuEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String spuNo;

    private Long categoryId;

    private Long brandId;

    private String name;

    private String subTitle;

    private String mainImage;

    private String detailHtml;

    private ProductStatus status;

    private LocalDateTime publishedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT)
    private Long createdBy;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updatedBy;

    @Version
    private Integer version;

    @TableLogic
    private Integer deleted;
}
