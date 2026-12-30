ALTER TABLE order_info
    ADD KEY idx_order_deleted_created_id (deleted, created_at, id);

ALTER TABLE after_sale
    ADD KEY idx_after_sale_deleted_created_id (deleted, created_at, id);
