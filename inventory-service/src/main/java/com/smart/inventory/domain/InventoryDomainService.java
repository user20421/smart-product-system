package com.smart.inventory.domain;

import com.smart.common.exception.BusinessException;
import com.smart.inventory.domain.enums.InventoryOperationType;
import com.smart.inventory.infrastructure.po.InventoryFlowEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class InventoryDomainService {

    public void validateReplay(
            InventoryFlowEntity flow,
            Long warehouseId,
            Long skuId,
            Long quantity,
            InventoryOperationType operationType
    ) {
        long expectedChangeQty = switch (operationType) {
            case INBOUND, RELEASE, RESTOCK -> quantity;
            case OUTBOUND, RESERVE, DEDUCT -> -quantity;
        };
        boolean matches = flow.getWarehouseId().equals(warehouseId)
                && flow.getSkuId().equals(skuId)
                && flow.getOperationType() == operationType
                && flow.getChangeQty() == expectedChangeQty;
        if (!matches) {
            throw new BusinessException(
                    "INVENTORY_REQUEST_CONFLICT",
                    "请求编号已被其他库存操作使用",
                    HttpStatus.CONFLICT
            );
        }
    }
}
