ALTER TABLE order_info
    DROP CHECK chk_order_status,
    ADD carrier VARCHAR(32) NULL AFTER expires_at,
    ADD tracking_no VARCHAR(64) NULL AFTER carrier,
    ADD shipped_at DATETIME(6) NULL AFTER tracking_no,
    ADD received_at DATETIME(6) NULL AFTER shipped_at;

ALTER TABLE order_info
    ADD CONSTRAINT chk_order_status CHECK (status IN ('PENDING_PAYMENT', 'PAYING', 'PAID', 'SHIPPED', 'COMPLETED', 'CANCELLING', 'CANCELLED')),
    ADD UNIQUE KEY uk_order_tracking_no (tracking_no);
