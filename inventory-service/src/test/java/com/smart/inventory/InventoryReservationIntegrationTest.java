package com.smart.inventory;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.api.PageResponse;
import com.smart.common.test.MySqlTestSupport;
import com.smart.inventory.api.dto.InventoryReserveRequest;
import com.smart.inventory.api.dto.InventoryRestockRequest;
import com.smart.common.exception.BusinessException;
import com.smart.inventory.domain.enums.InventoryOperationType;
import com.smart.inventory.controller.admin.response.InventoryStockResponse;
import com.smart.inventory.domain.enums.WarehouseStatus;
import com.smart.inventory.infrastructure.mapper.InventoryFlowMapper;
import com.smart.inventory.infrastructure.mapper.InventoryStockMapper;
import com.smart.inventory.infrastructure.mapper.WarehouseMapper;
import com.smart.inventory.infrastructure.po.InventoryFlowEntity;
import com.smart.inventory.infrastructure.po.InventoryStockEntity;
import com.smart.inventory.infrastructure.po.WarehouseEntity;
import com.smart.inventory.service.InventoryReservationService;
import com.smart.inventory.service.InventoryStockService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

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
    @Autowired
    private InventoryStockService inventoryStockService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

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

    @AfterEach
    void cleanTestData() {
        jdbcTemplate.update("DELETE FROM inventory_flow");
        jdbcTemplate.update("DELETE FROM inventory_stock");
        jdbcTemplate.update("DELETE FROM warehouse");
    }

    @Test
    void shouldPageStocksAndRejectDeepPages() {
        PageResponse<InventoryStockResponse> page = inventoryStockService.getStocks(1, 10, null, null);

        assertEquals(1, page.total());
        assertEquals(stockId, page.records().getFirst().id());
        assertThrows(BusinessException.class, () -> inventoryStockService.getStocks(10001, 10, null, null));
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

    @Test
    void shouldPreventOversellWhenReservationsAreConcurrent() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        try {
            List<Future<Void>> results = executor.invokeAll(List.of(
                    () -> {
                        awaitStart(start);
                        reserveConcurrently("ORDER-CONCURRENT-A", successes, conflicts);
                        return null;
                    },
                    () -> {
                        awaitStart(start);
                        reserveConcurrently("ORDER-CONCURRENT-B", successes, conflicts);
                        return null;
                    }
            ));
            for (Future<Void> result : results) {
                result.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, successes.get());
        assertEquals(1, conflicts.get());
        assertStock(5L, 15L);
        assertEquals(1,
                flowCount("ORDER-CONCURRENT-A", InventoryOperationType.RESERVE)
                        + flowCount("ORDER-CONCURRENT-B", InventoryOperationType.RESERVE)
        );
    }

    private void reserveConcurrently(String orderNo, AtomicInteger successes, AtomicInteger conflicts) {
        try {
            inventoryReservationService.reserve(new InventoryReserveRequest(101L, orderNo, SKU_ID, 15));
            successes.incrementAndGet();
        } catch (BusinessException exception) {
            conflicts.incrementAndGet();
        }
    }

    private void awaitStart(CountDownLatch start) throws InterruptedException {
        start.countDown();
        start.await();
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
