package com.smart.inventory;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.test.MySqlTestSupport;
import com.smart.inventory.api.dto.InventoryReserveRequest;
import com.smart.inventory.api.dto.InventoryRestockRequest;
import com.smart.common.exception.BusinessException;
import com.smart.inventory.domain.enums.InventoryOperationType;
import com.smart.inventory.domain.enums.WarehouseStatus;
import com.smart.inventory.infrastructure.mapper.InventoryFlowMapper;
import com.smart.inventory.infrastructure.mapper.InventoryStockMapper;
import com.smart.inventory.infrastructure.mapper.WarehouseMapper;
import com.smart.inventory.infrastructure.po.InventoryFlowEntity;
import com.smart.inventory.infrastructure.po.InventoryStockEntity;
import com.smart.inventory.infrastructure.po.WarehouseEntity;
import com.smart.inventory.service.InventoryReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(classes = InventoryServiceApplication.class)
class InventoryReservationIntegrationTest extends MySqlTestSupport {

    private static final long SKU_ID = 1001L;

    @Autowired
    private InventoryReservationService inventoryReservationService;
    @Autowired
    private InventoryStockMapper inventoryStockMapper;
    @Autowired
    private InventoryFlowMapper inventoryFlowMapper;
    @Autowired
    private WarehouseMapper warehouseMapper;

    private Long stockId;

    @BeforeEach
    void setUpStock() {
        LocalDateTime now = LocalDateTime.now();
        WarehouseEntity warehouse = new WarehouseEntity();
        warehouse.setCode("WH-RESERVATION");
        warehouse.setName("库存集成测试仓库");
        warehouse.setStatus(WarehouseStatus.ENABLED);
        warehouse.setCreatedAt(now);
        warehouse.setCreatedBy(0L);
        warehouse.setUpdatedAt(now);
        warehouse.setUpdatedBy(0L);
        warehouse.setVersion(0);
        warehouse.setDeleted(0);
        warehouseMapper.insert(warehouse);

        InventoryStockEntity stock = new InventoryStockEntity();
        stock.setWarehouseId(warehouse.getId());
        stock.setSkuId(SKU_ID);
        stock.setAvailableQty(20L);
        stock.setLockedQty(0L);
        stock.setVersion(0);
        stock.setDeleted(0);
        inventoryStockMapper.insert(stock);
        stockId = stock.getId();
    }

    @Test
    void shouldReserveDeductReleaseAndReplayOperations() {
        InventoryReserveRequest paidReservation = new InventoryReserveRequest(101L, "ORDER-PAID", SKU_ID, 2);
        inventoryReservationService.reserve(paidReservation);
        inventoryReservationService.reserve(paidReservation);
        assertStock(18L, 2L);
        assertEquals(1, flowCount("ORDER-PAID", InventoryOperationType.RESERVE));

        inventoryReservationService.deduct("ORDER-PAID");
        inventoryReservationService.deduct("ORDER-PAID");
        assertStock(18L, 0L);
        assertEquals(1, flowCount("ORDER-PAID", InventoryOperationType.DEDUCT));

        inventoryReservationService.reserve(new InventoryReserveRequest(102L, "ORDER-CANCELLED", SKU_ID, 3));
        assertStock(15L, 3L);
        inventoryReservationService.release("ORDER-CANCELLED");
        inventoryReservationService.release("ORDER-CANCELLED");
        assertStock(18L, 0L);
        assertEquals(1, flowCount("ORDER-CANCELLED", InventoryOperationType.RELEASE));

        InventoryRestockRequest restock = new InventoryRestockRequest(101L, "AS-1", "ORDER-PAID", SKU_ID, 1);
        inventoryReservationService.restock(restock);
        inventoryReservationService.restock(restock);
        assertStock(19L, 0L);
        assertEquals(1, flowCount("ORDER-PAID", InventoryOperationType.RESTOCK));
        assertThrows(BusinessException.class, () -> inventoryReservationService.restock(
                new InventoryRestockRequest(101L, "AS-2", "ORDER-PAID", SKU_ID, 2)
        ));
        assertStock(19L, 0L);
    }

    private void assertStock(long available, long locked) {
        InventoryStockEntity stock = inventoryStockMapper.selectById(stockId);
        assertEquals(available, stock.getAvailableQty());
        assertEquals(locked, stock.getLockedQty());
    }

    private long flowCount(String orderNo, InventoryOperationType operationType) {
        return inventoryFlowMapper.selectCount(
                Wrappers.lambdaQuery(InventoryFlowEntity.class)
                        .eq(InventoryFlowEntity::getRemark, orderNo)
                        .eq(InventoryFlowEntity::getOperationType, operationType)
        );
    }
}
