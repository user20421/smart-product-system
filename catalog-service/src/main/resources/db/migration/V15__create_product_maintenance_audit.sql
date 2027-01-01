CREATE TABLE product_maintenance_audit (
    id BIGINT NOT NULL AUTO_INCREMENT,
    action_id VARCHAR(64) NOT NULL,
    admin_id BIGINT NOT NULL,
    action_type VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    message VARCHAR(500),
    preview_json TEXT,
    result_json TEXT,
    action_created_at VARCHAR(40),
    expires_at VARCHAR(40),
    started_at VARCHAR(40),
    attempted TINYINT(1) NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_product_maintenance_audit_action (action_id, id),
    KEY idx_product_maintenance_audit_admin (admin_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
