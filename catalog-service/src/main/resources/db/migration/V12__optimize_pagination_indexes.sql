ALTER TABLE product_spu
    ADD KEY idx_spu_updated_id (updated_at, id),
    ADD KEY idx_spu_category_page (category_id, status, deleted, updated_at, id),
    ADD KEY idx_spu_brand_page (brand_id, status, deleted, updated_at, id);
