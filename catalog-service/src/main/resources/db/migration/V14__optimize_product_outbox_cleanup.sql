CREATE INDEX idx_product_outbox_cleanup
    ON product_outbox (status, published_at, id);
