package com.smart.product.infrastructure;

import com.smart.common.mybatis.AuditMetaObjectHandler;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuditMetaObjectHandlerTest {

    @Test
    void shouldRefreshUpdateTimeWhenPreviousValueExists() {
        LocalDateTime previous = LocalDateTime.of(2020, 1, 1, 0, 0);
        ProductSpuEntity entity = new ProductSpuEntity();
        entity.setUpdatedAt(previous);
        entity.setUpdatedBy(99L);
        AuditMetaObjectHandler handler = new AuditMetaObjectHandler();

        handler.updateFill(SystemMetaObject.forObject(entity));

        assertTrue(entity.getUpdatedAt().isAfter(previous));
        assertEquals(0L, entity.getUpdatedBy());
    }
}
