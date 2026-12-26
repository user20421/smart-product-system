CREATE TABLE product_sku (
    id BIGINT NOT NULL,
    spu_id BIGINT NOT NULL,
    sku_no VARCHAR(40) NOT NULL,
    sku_name VARCHAR(1024) NOT NULL,
    spec_fingerprint CHAR(64) NOT NULL,
    price DECIMAL(18, 2) NOT NULL,
    market_price DECIMAL(18, 2) NULL,
    barcode VARCHAR(32) NULL,
    image_url VARCHAR(512) NULL,
    status VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at DATETIME(6) NOT NULL,
    updated_by BIGINT NOT NULL DEFAULT 0,
    version INT NOT NULL DEFAULT 0,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sku_no (sku_no),
    UNIQUE KEY uk_sku_barcode (barcode),
    UNIQUE KEY uk_spu_spec_fingerprint (spu_id, spec_fingerprint),
    KEY idx_sku_spu_status (spu_id, status, deleted),
    CONSTRAINT fk_sku_spu FOREIGN KEY (spu_id) REFERENCES product_spu (id),
    CONSTRAINT chk_sku_price CHECK (price > 0),
    CONSTRAINT chk_sku_market_price CHECK (market_price IS NULL OR market_price > 0),
    CONSTRAINT chk_sku_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_sku_deleted CHECK (deleted IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE product_sku_spec (
    id BIGINT NOT NULL,
    sku_id BIGINT NOT NULL,
    spec_name VARCHAR(32) NOT NULL,
    spec_value VARCHAR(64) NOT NULL,
    sort INT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sku_spec_name (sku_id, spec_name),
    KEY idx_sku_spec_value (spec_name, spec_value),
    CONSTRAINT fk_sku_spec_sku FOREIGN KEY (sku_id) REFERENCES product_sku (id) ON DELETE CASCADE,
    CONSTRAINT chk_sku_spec_sort CHECK (sort > 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
