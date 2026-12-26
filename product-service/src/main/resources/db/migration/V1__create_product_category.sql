CREATE TABLE product_category (
    id BIGINT NOT NULL,
    parent_id BIGINT NOT NULL DEFAULT 0,
    name VARCHAR(64) NOT NULL,
    level TINYINT UNSIGNED NOT NULL,
    path VARCHAR(512) NOT NULL,
    sort INT NOT NULL DEFAULT 0,
    status VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at DATETIME(6) NOT NULL,
    updated_by BIGINT NOT NULL DEFAULT 0,
    version INT NOT NULL DEFAULT 0,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_category_parent (parent_id, deleted, status, sort),
    KEY idx_category_name (parent_id, name, deleted),
    CONSTRAINT chk_category_parent CHECK (parent_id >= 0),
    CONSTRAINT chk_category_level CHECK (level BETWEEN 1 AND 3),
    CONSTRAINT chk_category_sort CHECK (sort >= 0),
    CONSTRAINT chk_category_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_category_deleted CHECK (deleted IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
