CREATE TABLE product_spu (
    id BIGINT NOT NULL,
    spu_no VARCHAR(40) NOT NULL,
    category_id BIGINT NOT NULL,
    brand_id BIGINT NOT NULL,
    name VARCHAR(128) NOT NULL,
    sub_title VARCHAR(255) NULL,
    main_image VARCHAR(512) NULL,
    detail_html MEDIUMTEXT NULL,
    status VARCHAR(24) NOT NULL,
    published_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    created_by BIGINT NOT NULL DEFAULT 0,
    updated_at DATETIME(6) NOT NULL,
    updated_by BIGINT NOT NULL DEFAULT 0,
    version INT NOT NULL DEFAULT 0,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_spu_no (spu_no),
    KEY idx_spu_category_status (category_id, status, deleted),
    KEY idx_spu_brand_status (brand_id, status, deleted),
    KEY idx_spu_name (name, deleted),
    CONSTRAINT fk_spu_category FOREIGN KEY (category_id) REFERENCES product_category (id),
    CONSTRAINT fk_spu_brand FOREIGN KEY (brand_id) REFERENCES product_brand (id),
    CONSTRAINT chk_spu_status CHECK (status IN ('DRAFT', 'PENDING', 'APPROVED', 'ON_SHELF', 'OFF_SHELF', 'REJECTED')),
    CONSTRAINT chk_spu_deleted CHECK (deleted IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
