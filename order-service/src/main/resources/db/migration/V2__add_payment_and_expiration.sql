ALTER TABLE order_info
    DROP CHECK chk_order_status,
    ADD paid_at DATETIME(6) NULL AFTER cancelled_at,
    ADD expires_at DATETIME(6) NULL AFTER paid_at;

UPDATE order_info
SET expires_at = created_at + INTERVAL 15 MINUTE
WHERE expires_at IS NULL;

ALTER TABLE order_info
    MODIFY expires_at DATETIME(6) NOT NULL,
    ADD CONSTRAINT chk_order_status CHECK (status IN ('PENDING_PAYMENT', 'PAYING', 'PAID', 'CANCELLING', 'CANCELLED'));

CREATE TABLE payment_record (
    id BIGINT NOT NULL,
    payment_no VARCHAR(40) NOT NULL,
    order_id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    order_no VARCHAR(32) NOT NULL,
    request_no VARCHAR(64) NOT NULL,
    amount DECIMAL(18, 2) NOT NULL,
    channel VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_payment_no (payment_no),
    UNIQUE KEY uk_payment_order (order_id),
    UNIQUE KEY uk_payment_member_request (member_id, request_no),
    KEY idx_payment_member_created (member_id, created_at),
    CONSTRAINT fk_payment_order FOREIGN KEY (order_id) REFERENCES order_info (id),
    CONSTRAINT chk_payment_amount CHECK (amount >= 0),
    CONSTRAINT chk_payment_channel CHECK (channel IN ('SIMULATED')),
    CONSTRAINT chk_payment_status CHECK (status IN ('SUCCESS'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
