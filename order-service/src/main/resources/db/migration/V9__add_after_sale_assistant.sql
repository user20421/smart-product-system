CREATE TABLE after_sale_assistant_setting (
    id BIGINT NOT NULL,
    mode VARCHAR(16) NOT NULL,
    auto_approve_max_amount DECIMAL(18, 2) NOT NULL,
    after_sale_max_age_days INT NOT NULL,
    auto_reject_enabled TINYINT NOT NULL DEFAULT 1,
    version INT NOT NULL DEFAULT 0,
    updated_at DATETIME(6) NOT NULL,
    updated_by BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT chk_after_sale_assistant_mode CHECK (mode IN ('REVIEW_ONLY', 'AUTO', 'DISABLED')),
    CONSTRAINT chk_after_sale_assistant_amount CHECK (auto_approve_max_amount >= 0),
    CONSTRAINT chk_after_sale_max_age_days CHECK (after_sale_max_age_days BETWEEN 1 AND 30)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO after_sale_assistant_setting (
    id, mode, auto_approve_max_amount, after_sale_max_age_days,
    auto_reject_enabled, version, updated_at, updated_by
) VALUES (1, 'REVIEW_ONLY', 100.00, 7, 1, 0, NOW(6), 0);

CREATE TABLE after_sale_review_audit (
    id BIGINT NOT NULL AUTO_INCREMENT,
    review_id VARCHAR(64) NOT NULL,
    admin_id BIGINT NOT NULL,
    after_sale_id BIGINT NOT NULL,
    after_sale_version INT NOT NULL,
    mode VARCHAR(16) NOT NULL,
    status VARCHAR(32) NOT NULL,
    decision VARCHAR(16) NOT NULL,
    summary VARCHAR(500) NOT NULL,
    analysis_json TEXT,
    critic_json TEXT,
    rules_json TEXT,
    result_json TEXT,
    message VARCHAR(500),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_after_sale_review_audit_review (review_id, id),
    KEY idx_after_sale_review_audit_sale (after_sale_id, id),
    KEY idx_after_sale_review_audit_admin (admin_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
