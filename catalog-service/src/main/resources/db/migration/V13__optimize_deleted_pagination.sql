ALTER TABLE product_spu
    ADD KEY idx_spu_deleted_updated_id (deleted, updated_at, id);
