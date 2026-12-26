DELETE FROM cart_item WHERE deleted = 1;

ALTER TABLE cart_item
    MODIFY quantity INT NOT NULL,
    DROP CHECK chk_cart_deleted,
    DROP INDEX idx_cart_member,
    DROP COLUMN deleted;

CREATE INDEX idx_cart_member ON cart_item (member_id, selected);
