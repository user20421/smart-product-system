package com.smart.search.service;

import com.smart.common.api.SortCursor;
import com.smart.search.domain.StorefrontProductQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.function.LongSupplier;

@Service
public class ProductSearchCountService {

    private static final Logger log = LoggerFactory.getLogger(ProductSearchCountService.class);
    private static final Duration COUNT_TTL = Duration.ofSeconds(5);
    private static final Duration VERSION_TTL = Duration.ofDays(30);

    private final StringRedisTemplate redisTemplate;
    private final String keyPrefix;

    public ProductSearchCountService(
            StringRedisTemplate redisTemplate,
            @Value("${search.count-key-prefix:search:count:}") String keyPrefix
    ) {
        this.redisTemplate = redisTemplate;
        this.keyPrefix = keyPrefix;
    }

    public long count(StorefrontProductQuery query, LongSupplier loader) {
        String version = version();
        String context = context(query);
        String key = keyPrefix + version + ":" + context;
        try {
            String cached = redisTemplate.opsForValue().get(key);
            if (cached != null) {
                return Long.parseLong(cached);
            }
        } catch (RuntimeException exception) {
            log.warn("Product search count cache is unavailable: {}", exception.getClass().getSimpleName());
        }
        long total = loader.getAsLong();
        try {
            redisTemplate.opsForValue().set(key, String.valueOf(total), COUNT_TTL);
        } catch (RuntimeException exception) {
            log.warn("Product search count cache update failed: {}", exception.getClass().getSimpleName());
        }
        return total;
    }

    public void evict() {
        try {
            String versionKey = keyPrefix + "version";
            redisTemplate.opsForValue().increment(versionKey);
            redisTemplate.expire(versionKey, VERSION_TTL);
        } catch (RuntimeException exception) {
            log.warn("Product search count cache eviction failed: {}", exception.getClass().getSimpleName());
        }
    }

    private String version() {
        try {
            String version = redisTemplate.opsForValue().get(keyPrefix + "version");
            return version == null ? "0" : version;
        } catch (RuntimeException exception) {
            return "unavailable";
        }
    }

    private String context(StorefrontProductQuery query) {
        return SortCursor.context(
                String.valueOf(query.keyword()),
                String.valueOf(query.categoryId()),
                String.valueOf(query.brandId()),
                String.valueOf(query.minPrice()),
                String.valueOf(query.maxPrice()),
                String.valueOf(query.specName()),
                String.valueOf(query.specValue())
        );
    }
}
