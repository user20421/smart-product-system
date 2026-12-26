CREATE TABLE product_outbox (
    id BIGINT NOT NULL,
    event_id VARCHAR(36) NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    aggregate_id VARCHAR(64) NOT NULL,
    payload LONGTEXT NOT NULL,
    status VARCHAR(16) NOT NULL,
    retry_count INT NOT NULL DEFAULT 0,
    next_retry_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    published_at DATETIME(6) NULL,
    version INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_product_outbox_event_id (event_id),
    KEY idx_product_outbox_publish (status, next_retry_at),
    KEY idx_product_outbox_aggregate (aggregate_id, created_at),
    CONSTRAINT chk_product_outbox_status CHECK (status IN ('PENDING', 'RETRY', 'PUBLISHED')),
    CONSTRAINT chk_product_outbox_retry CHECK (retry_count >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
