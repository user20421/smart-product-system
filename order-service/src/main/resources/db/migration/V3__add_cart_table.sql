CREATE TABLE IF NOT EXISTS cart_item (
    id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    sku_id BIGINT NOT NULL,
    sku_name VARCHAR(1024) NOT NULL,
    sku_price DECIMAL(18, 2) NOT NULL,
    image_url VARCHAR(512) NULL,
    quantity INT NOT NULL,
    selected TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_cart_member_sku (member_id, sku_id),
    KEY idx_cart_member (member_id, selected),
    CONSTRAINT chk_cart_quantity CHECK (quantity > 0),
    CONSTRAINT chk_cart_selected CHECK (selected IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
