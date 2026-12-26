package com.smart.order.infrastructure;

import com.smart.common.test.MySqlContainerSupport;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.OrderEntity;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@SpringBootTest(classes = OrderDatabaseIntegrationTest.DatabaseConfiguration.class)
class OrderDatabaseIntegrationTest extends MySqlContainerSupport {

    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private Flyway flyway;

    @Test
    void shouldMigrateSchemaAndCrudOrder() {
        OrderEntity order = new OrderEntity();
        order.setOrderNo("ORDER-INTEGRATION-1");
        order.setMemberId(1001L);
        order.setRequestNo("REQUEST-INTEGRATION-1");
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setTotalQuantity(2);
        order.setTotalAmount(new BigDecimal("199.00"));
        order.setReceiverName("测试收货人");
        order.setReceiverPhone("13900000002");
        order.setProvince("浙江省");
        order.setCity("杭州市");
        order.setDistrict("西湖区");
        order.setDetail("集成测试地址");
        order.setExpiresAt(LocalDateTime.now().plusMinutes(15));
        order.setVersion(0);
        order.setDeleted(0);
        orderMapper.insert(order);

        OrderEntity saved = orderMapper.selectById(order.getId());
        assertNotNull(saved);
        assertEquals(new BigDecimal("199.00"), saved.getTotalAmount());
        assertNotNull(saved.getCreatedAt());
        assertEquals("3", flyway.info().current().getVersion().getVersion());

        saved.setStatus(OrderStatus.CANCELLED);
        saved.setCancelledAt(LocalDateTime.now());
        orderMapper.updateById(saved);
        assertEquals(OrderStatus.CANCELLED, orderMapper.selectById(order.getId()).getStatus());

        orderMapper.deleteById(order.getId());
        assertNull(orderMapper.selectById(order.getId()));
    }

    @Configuration(proxyBeanMethods = false)
    @MapperScan("com.smart.order.infrastructure.mapper")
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
