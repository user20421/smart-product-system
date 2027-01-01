package com.smart.product.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.product.infrastructure.po.ProductMaintenanceAuditEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ProductMaintenanceAuditMapper extends BaseMapper<ProductMaintenanceAuditEntity> {
}
