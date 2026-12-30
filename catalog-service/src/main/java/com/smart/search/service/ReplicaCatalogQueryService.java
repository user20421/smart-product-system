package com.smart.search.service;

import com.smart.product.infrastructure.po.BrandEntity;
import com.smart.product.infrastructure.po.CategoryEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.search.domain.StorefrontProductQuery;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class ReplicaCatalogQueryService {

    private static final Logger log = LoggerFactory.getLogger(ReplicaCatalogQueryService.class);

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final HikariDataSource dataSource;
    private final int maxLagSeconds;
    private final boolean enabled;
    private final AtomicBoolean available = new AtomicBoolean(true);

    public ReplicaCatalogQueryService(
            @Value("${search.replica.host:localhost}") String host,
            @Value("${search.replica.port:3307}") int port,
            @Value("${search.replica.database:smart_product_catalog}") String database,
            @Value("${search.replica.username:readonly_app}") String username,
            @Value("${search.replica.password:Readonly@123456}") String password,
            @Value("${search.replica.max-lag-seconds:5}") int maxLagSeconds,
            @Value("${search.replica.enabled:true}") boolean enabled
    ) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:mysql://" + host + ":" + port + "/" + database
                + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true");
        config.setUsername(username);
        config.setPassword(password);
        config.setReadOnly(true);
        config.setMaximumPoolSize(2);
        config.setConnectionTimeout(2000);
        config.setValidationTimeout(1000);
        config.setInitializationFailTimeout(0);
        config.setPoolName("catalog-replica-read");
        this.dataSource = new HikariDataSource(config);
        this.jdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
        this.maxLagSeconds = maxLagSeconds;
        this.enabled = enabled;
    }

    public Optional<Long> countStorefront(StorefrontProductQuery query) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM product_spu spu");
        MapSqlParameterSource params = new MapSqlParameterSource();
        sql.append(filters(query, params));
        return query(() -> jdbcTemplate.queryForObject(sql.toString(), params, Long.class));
    }

    public Optional<List<ProductSpuEntity>> selectStorefrontPage(StorefrontProductQuery query) {
        StringBuilder sql = new StringBuilder("""
                SELECT spu.* FROM product_spu spu
                JOIN (SELECT spu.id FROM product_spu spu
                """);
        MapSqlParameterSource params = new MapSqlParameterSource();
        sql.append(filters(query, params));
        if (query.cursorUpdatedAt() != null) {
            sql.append(" AND (spu.updated_at < :cursorUpdatedAt OR (spu.updated_at = :cursorUpdatedAt AND spu.id < :cursorId))");
            params.addValue("cursorUpdatedAt", query.cursorUpdatedAt());
            params.addValue("cursorId", query.cursorId());
        }
        sql.append(" ORDER BY spu.updated_at DESC, spu.id DESC LIMIT ")
                .append(query.offset()).append(", ").append(query.limit())
                .append(") page_ids ON page_ids.id = spu.id ORDER BY spu.updated_at DESC, spu.id DESC");
        return query(() -> jdbcTemplate.query(sql.toString(), params, new BeanPropertyRowMapper<>(ProductSpuEntity.class)));
    }

    public Optional<List<CategoryEntity>> selectEnabledCategories() {
        return query(() -> jdbcTemplate.query(
                "SELECT * FROM product_category WHERE status = 'ENABLED' AND deleted = 0 ORDER BY sort, id",
                new BeanPropertyRowMapper<>(CategoryEntity.class)
        ));
    }

    public Optional<List<BrandEntity>> selectEnabledBrands() {
        return query(() -> jdbcTemplate.query(
                "SELECT * FROM product_brand WHERE status = 'ENABLED' AND deleted = 0 ORDER BY sort, id",
                new BeanPropertyRowMapper<>(BrandEntity.class)
        ));
    }

    public boolean isAvailable() {
        if (!enabled) {
            return false;
        }
        try {
            var status = jdbcTemplate.queryForMap("SHOW REPLICA STATUS", new MapSqlParameterSource());
            boolean ioRunning = "Yes".equalsIgnoreCase(String.valueOf(status.get("Replica_IO_Running")));
            boolean sqlRunning = "Yes".equalsIgnoreCase(String.valueOf(status.get("Replica_SQL_Running")));
            Object lag = status.get("Seconds_Behind_Source");
            boolean acceptableLag = lag != null && Long.parseLong(lag.toString()) <= maxLagSeconds;
            return ioRunning && sqlRunning && acceptableLag;
        } catch (DataAccessException | NumberFormatException exception) {
            return false;
        }
    }

    private <T> Optional<T> query(QuerySupplier<T> supplier) {
        if (!enabled) {
            return Optional.empty();
        }
        if (!isAvailable()) {
            markUnavailable();
            return Optional.empty();
        }
        try {
            T result = supplier.get();
            markAvailable();
            return Optional.ofNullable(result);
        } catch (DataAccessException exception) {
            markUnavailable();
            return Optional.empty();
        }
    }

    private void markUnavailable() {
        if (available.compareAndSet(true, false)) {
            log.warn("MySQL replica is unavailable; fallback to primary");
        }
    }

    private void markAvailable() {
        if (available.compareAndSet(false, true)) {
            log.info("MySQL replica recovered; read-only queries use replica again");
        }
    }

    private String filters(StorefrontProductQuery query, MapSqlParameterSource params) {
        StringBuilder sql = new StringBuilder(" WHERE spu.status = 'ON_SHELF' AND spu.deleted = 0")
                .append(" AND EXISTS (SELECT 1 FROM product_sku enabled_sku WHERE enabled_sku.spu_id = spu.id")
                .append(" AND enabled_sku.status = 'ENABLED' AND enabled_sku.deleted = 0)");
        if (query.keyword() != null && !query.keyword().isEmpty()) {
            sql.append(" AND (spu.name LIKE CONCAT('%', :keyword, '%')")
                    .append(" OR spu.sub_title LIKE CONCAT('%', :keyword, '%')")
                    .append(" OR spu.spu_no LIKE CONCAT('%', :keyword, '%'))");
            params.addValue("keyword", query.keyword());
        }
        if (query.categoryId() != null) {
            sql.append(" AND (spu.category_id = :categoryId OR EXISTS (")
                    .append("SELECT 1 FROM product_category category WHERE category.id = spu.category_id")
                    .append(" AND CONCAT(category.path, '/') LIKE CONCAT('%/', :categoryId, '/%'))");
            params.addValue("categoryId", query.categoryId());
        }
        if (query.brandId() != null) {
            sql.append(" AND spu.brand_id = :brandId");
            params.addValue("brandId", query.brandId());
        }
        if (query.minPrice() != null || query.maxPrice() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM product_sku price_sku WHERE price_sku.spu_id = spu.id")
                    .append(" AND price_sku.status = 'ENABLED' AND price_sku.deleted = 0");
            if (query.minPrice() != null) {
                sql.append(" AND price_sku.price >= :minPrice");
                params.addValue("minPrice", query.minPrice());
            }
            if (query.maxPrice() != null) {
                sql.append(" AND price_sku.price <= :maxPrice");
                params.addValue("maxPrice", query.maxPrice());
            }
            sql.append(")");
        }
        if (query.specName() != null && query.specValue() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM product_sku spec_sku")
                    .append(" JOIN product_sku_spec sku_spec ON sku_spec.sku_id = spec_sku.id")
                    .append(" WHERE spec_sku.spu_id = spu.id AND spec_sku.status = 'ENABLED' AND spec_sku.deleted = 0")
                    .append(" AND sku_spec.spec_name = :specName AND sku_spec.spec_value = :specValue)");
            params.addValue("specName", query.specName());
            params.addValue("specValue", query.specValue());
        }
        return sql.toString();
    }

    @PreDestroy
    public void close() {
        dataSource.close();
    }

    @FunctionalInterface
    private interface QuerySupplier<T> {
        T get() throws DataAccessException;
    }
}
