package com.smart.inventory.infrastructure;

import com.smart.common.test.MySqlContainerSupport;
import com.smart.inventory.domain.enums.WarehouseStatus;
import com.smart.inventory.infrastructure.mapper.InventoryStockMapper;
import com.smart.inventory.infrastructure.mapper.WarehouseMapper;
import com.smart.inventory.infrastructure.po.InventoryStockEntity;
import com.smart.inventory.infrastructure.po.WarehouseEntity;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@SpringBootTest(classes = InventoryDatabaseIntegrationTest.DatabaseConfiguration.class)
class InventoryDatabaseIntegrationTest extends MySqlContainerSupport {

    @Autowired
    private WarehouseMapper warehouseMapper;
    @Autowired
    private InventoryStockMapper inventoryStockMapper;
    @Autowired
    private Flyway flyway;

    @Test
    void shouldMigrateSchemaAndUpdateRealStock() {
        LocalDateTime now = LocalDateTime.now();
        WarehouseEntity warehouse = new WarehouseEntity();
        warehouse.setCode("WH-INTEGRATION");
        warehouse.setName("集成测试仓库");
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
        stock.setSkuId(1001L);
        stock.setAvailableQty(10L);
        stock.setLockedQty(0L);
        stock.setVersion(0);
        stock.setDeleted(0);
        inventoryStockMapper.insert(stock);

        assertEquals(1, inventoryStockMapper.reserveStock(warehouse.getId(), 1001L, 3, 1001L));
        InventoryStockEntity reserved = inventoryStockMapper.selectById(stock.getId());
        assertEquals(7L, reserved.getAvailableQty());
        assertEquals(3L, reserved.getLockedQty());
        assertEquals("4", flyway.info().current().getVersion().getVersion());

        assertEquals(1, inventoryStockMapper.releaseStock(warehouse.getId(), 1001L, 2L, 1001L));
        assertEquals(1, inventoryStockMapper.deductLockedStock(warehouse.getId(), 1001L, 1L, 1001L));
        InventoryStockEntity updated = inventoryStockMapper.selectById(stock.getId());
        assertEquals(9L, updated.getAvailableQty());
        assertEquals(0L, updated.getLockedQty());

        inventoryStockMapper.deleteById(stock.getId());
        warehouseMapper.deleteById(warehouse.getId());
        assertNull(inventoryStockMapper.selectById(stock.getId()));
        assertNull(warehouseMapper.selectById(warehouse.getId()));
    }

    @Configuration(proxyBeanMethods = false)
    @MapperScan("com.smart.inventory.infrastructure.mapper")
    @ImportAutoConfiguration({
            DataSourceAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class,
            FlywayAutoConfiguration.class,
            com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration.class,
            com.smart.common.mybatis.MybatisPlusAutoConfiguration.class
    })
    static class DatabaseConfiguration {
    }
}
