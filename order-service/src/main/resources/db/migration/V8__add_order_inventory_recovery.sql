CREATE TABLE order_inventory_recovery (
    id BIGINT NOT NULL,
    order_no VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    retry_count INT NOT NULL DEFAULT 0,
    next_retry_at DATETIME(6) NOT NULL,
    last_error VARCHAR(1000) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_inventory_recovery_order (order_no),
    KEY idx_order_inventory_recovery_scan (status, next_retry_at),
    CONSTRAINT chk_order_inventory_recovery_status CHECK (status IN ('IN_PROGRESS', 'PENDING', 'RETRY', 'COMPLETED')),
    CONSTRAINT chk_order_inventory_recovery_retry CHECK (retry_count >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
