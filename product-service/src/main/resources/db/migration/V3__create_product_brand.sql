CREATE TABLE product_brand (
    id BIGINT NOT NULL,
    name VARCHAR(64) NOT NULL,
    english_name VARCHAR(100) NOT NULL,
    logo_url VARCHAR(512) NULL,
    first_letter CHAR(1) NOT NULL,
    description VARCHAR(500) NULL,
    sort INT NOT NULL DEFAULT 0,
    status VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at DATETIME(6) NOT NULL,
    updated_by BIGINT NOT NULL DEFAULT 0,
    version INT NOT NULL DEFAULT 0,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_brand_name (name, deleted),
    KEY idx_brand_english_name (english_name, deleted),
    KEY idx_brand_status_sort (status, deleted, sort, id),
    CONSTRAINT chk_brand_first_letter CHECK (first_letter REGEXP '^[A-Z]$'),
    CONSTRAINT chk_brand_sort CHECK (sort >= 0),
    CONSTRAINT chk_brand_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_brand_deleted CHECK (deleted IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
