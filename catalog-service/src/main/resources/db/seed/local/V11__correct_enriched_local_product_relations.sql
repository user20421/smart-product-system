INSERT IGNORE INTO product_category (
    id, parent_id, name, level, path, sort, status,
    created_at, created_by, updated_at, updated_by, version, deleted
) VALUES
    (3200, 3000, '运动鞋服', 2, '/3000/3200/', 20, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (3210, 3200, '跑步鞋', 3, '/3000/3200/3210/', 10, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0);

INSERT IGNORE INTO product_brand (
    id, name, english_name, logo_url, first_letter, description, sort, status,
    created_at, created_by, updated_at, updated_by, version, deleted
) VALUES
    (10000, '海尔', 'Haier', NULL, 'H', '家电与智能家居品牌', 110, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (10010, '海信', 'Hisense', NULL, 'H', '电视与显示设备品牌', 120, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (10020, '美的', 'Midea', NULL, 'M', '综合家电品牌', 130, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (10030, '格力', 'Gree', NULL, 'G', '空调与家电品牌', 140, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (10040, '李宁', 'Li-Ning', NULL, 'L', '运动鞋服品牌', 150, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (10050, '亿健', 'Yijian', NULL, 'Y', '家庭健身器材品牌', 160, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0);

UPDATE product_spu
SET brand_id = CASE id
    WHEN 40002 THEN 10000
    WHEN 40003 THEN 10010
    WHEN 40004 THEN 10020
    WHEN 40005 THEN 10000
    WHEN 40006 THEN 10030
    WHEN 40007 THEN 10040
    WHEN 40008 THEN 10050
    ELSE brand_id
END,
category_id = CASE id
    WHEN 40007 THEN 3210
    ELSE category_id
END,
updated_at = NOW(6),
version = version + 1
WHERE id BETWEEN 40002 AND 40008;
