INSERT INTO warehouse (
    id, code, name, status, created_at, created_by, updated_at, updated_by, version, deleted
) VALUES
    (1, 'WH001', '中心仓', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (2, 'WH002', '华东仓', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0);

INSERT INTO inventory_stock (
    id, warehouse_id, sku_id, available_qty, locked_qty,
    created_at, created_by, updated_at, updated_by, version, deleted
) VALUES
    (1000, 1, 20000, 100, 5, NOW(6), 0, NOW(6), 0, 0, 0),
    (1010, 1, 20010, 80, 0, NOW(6), 0, NOW(6), 0, 0, 0),
    (1020, 1, 20100, 60, 0, NOW(6), 0, NOW(6), 0, 0, 0),
    (1030, 1, 20110, 40, 0, NOW(6), 0, NOW(6), 0, 0, 0),
    (1040, 1, 20200, 45, 0, NOW(6), 0, NOW(6), 0, 0, 0),
    (1050, 1, 20300, 70, 0, NOW(6), 0, NOW(6), 0, 0, 0),
    (1060, 1, 20400, 200, 10, NOW(6), 0, NOW(6), 0, 0, 0),
    (1070, 1, 20410, 150, 0, NOW(6), 0, NOW(6), 0, 0, 0),
    (1080, 1, 20500, 120, 0, NOW(6), 0, NOW(6), 0, 0, 0),
    (1100, 2, 20000, 30, 0, NOW(6), 0, NOW(6), 0, 0, 0),
    (1110, 2, 20400, 50, 0, NOW(6), 0, NOW(6), 0, 0, 0),
    (1120, 2, 20500, 20, 0, NOW(6), 0, NOW(6), 0, 0, 0);

INSERT INTO inventory_flow (
    id, flow_no, request_no, warehouse_id, sku_id, biz_type, operation_type,
    change_qty, before_qty, after_qty, operator_id, remark, created_at
) VALUES
    (5000, 'FLOW20260001', 'OPENING-1000', 1, 20000, 'LOCAL_INIT', 'INBOUND', 100, 0, 100, 0, '中心仓初始化库存', NOW(6)),
    (5010, 'FLOW20260002', 'OPENING-1010', 1, 20010, 'LOCAL_INIT', 'INBOUND', 80, 0, 80, 0, '中心仓初始化库存', NOW(6)),
    (5020, 'FLOW20260003', 'OPENING-1020', 1, 20100, 'LOCAL_INIT', 'INBOUND', 60, 0, 60, 0, '中心仓初始化库存', NOW(6)),
    (5030, 'FLOW20260004', 'OPENING-1030', 1, 20110, 'LOCAL_INIT', 'INBOUND', 40, 0, 40, 0, '中心仓初始化库存', NOW(6)),
    (5040, 'FLOW20260005', 'OPENING-1040', 1, 20200, 'LOCAL_INIT', 'INBOUND', 45, 0, 45, 0, '中心仓初始化库存', NOW(6)),
    (5050, 'FLOW20260006', 'OPENING-1050', 1, 20300, 'LOCAL_INIT', 'INBOUND', 70, 0, 70, 0, '中心仓初始化库存', NOW(6)),
    (5060, 'FLOW20260007', 'OPENING-1060', 1, 20400, 'LOCAL_INIT', 'INBOUND', 200, 0, 200, 0, '中心仓初始化库存', NOW(6)),
    (5070, 'FLOW20260008', 'OPENING-1070', 1, 20410, 'LOCAL_INIT', 'INBOUND', 150, 0, 150, 0, '中心仓初始化库存', NOW(6)),
    (5080, 'FLOW20260009', 'OPENING-1080', 1, 20500, 'LOCAL_INIT', 'INBOUND', 120, 0, 120, 0, '中心仓初始化库存', NOW(6)),
    (5100, 'FLOW20260010', 'OPENING-1100', 2, 20000, 'LOCAL_INIT', 'INBOUND', 30, 0, 30, 0, '华东仓初始化库存', NOW(6)),
    (5110, 'FLOW20260011', 'OPENING-1110', 2, 20400, 'LOCAL_INIT', 'INBOUND', 50, 0, 50, 0, '华东仓初始化库存', NOW(6)),
    (5120, 'FLOW20260012', 'OPENING-1120', 2, 20500, 'LOCAL_INIT', 'INBOUND', 20, 0, 20, 0, '华东仓初始化库存', NOW(6));
