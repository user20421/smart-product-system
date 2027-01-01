package com.smart.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@EnableFeignClients(basePackages = {"com.smart.product.api", "com.smart.ai.order", "com.smart.ai.agent", "com.smart.ai.inspection"})
@SpringBootApplication(scanBasePackages = "com.smart.ai")
public class AiServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiServiceApplication.class, args);
    }
}
