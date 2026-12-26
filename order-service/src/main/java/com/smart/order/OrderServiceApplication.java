package com.smart.order;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@EnableFeignClients(basePackages = {"com.smart.product.api", "com.smart.user.api", "com.smart.inventory.api"})
@MapperScan({"com.smart.order.infrastructure.mapper", "com.smart.cart.infrastructure.mapper"})
@SpringBootApplication(scanBasePackages = {"com.smart.order", "com.smart.cart"})
public class OrderServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }
}
