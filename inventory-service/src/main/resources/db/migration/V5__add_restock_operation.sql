ALTER TABLE inventory_flow
    DROP CHECK chk_flow_operation_type,
    MODIFY operation_type VARCHAR(16) NOT NULL,
    ADD CONSTRAINT chk_flow_operation_type CHECK (operation_type IN ('INBOUND', 'OUTBOUND', 'RESERVE', 'RELEASE', 'DEDUCT', 'RESTOCK'));
