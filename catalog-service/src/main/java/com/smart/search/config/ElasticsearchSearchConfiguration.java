package com.smart.search.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.elasticsearch.repository.config.EnableElasticsearchRepositories;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "search.backend", havingValue = "elasticsearch")
@EnableElasticsearchRepositories("com.smart.search.infrastructure.elasticsearch")
public class ElasticsearchSearchConfiguration {
}
