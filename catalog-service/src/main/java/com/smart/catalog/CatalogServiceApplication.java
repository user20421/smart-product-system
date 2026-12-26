package com.smart.catalog;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.elasticsearch.repository.config.EnableElasticsearchRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@EnableElasticsearchRepositories("com.smart.search.infrastructure.elasticsearch")
@MapperScan("com.smart.product.infrastructure.mapper")
@SpringBootApplication(scanBasePackages = {"com.smart.product", "com.smart.search"})
public class CatalogServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CatalogServiceApplication.class, args);
    }
}
