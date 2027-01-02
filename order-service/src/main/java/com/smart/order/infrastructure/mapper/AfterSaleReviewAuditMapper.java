package com.smart.order.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.order.infrastructure.po.AfterSaleReviewAuditEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface AfterSaleReviewAuditMapper extends BaseMapper<AfterSaleReviewAuditEntity> {

    @Select("""
            SELECT a.id
            FROM after_sale a
            WHERE a.deleted = 0 AND a.status = 'PENDING'
              AND NOT EXISTS (
                  SELECT 1 FROM after_sale_review_audit r
                  WHERE r.after_sale_id = a.id
                    AND r.mode IN ('PREVIEW', 'ALL_AUTO')
                    AND (#{mode} = 'PREVIEW' OR r.mode = 'ALL_AUTO')
              )
            ORDER BY a.created_at, a.id
            LIMIT #{limit}
            """)
    List<Long> findPendingAutomatic(@Param("limit") int limit, @Param("mode") String mode);
}
