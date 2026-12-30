ALTER TABLE order_info
    ADD KEY idx_order_created_id (created_at, id),
    ADD KEY idx_order_status_created_id (status, created_at, id);

ALTER TABLE after_sale
    ADD KEY idx_after_sale_created_id (created_at, id);
