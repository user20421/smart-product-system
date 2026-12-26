INSERT INTO product_sku (
    id, spu_id, sku_no, sku_name, spec_fingerprint, price, market_price, barcode,
    image_url, status, created_at, created_by, updated_at, updated_by, version, deleted
) VALUES
    (20000, 10000, 'SKU20260001', '华为 Mate 80 256GB / 白色', SHA2('容量=256GB|颜色=白色', 256), 4999.00, 5299.00, '690000000001', 'https://example.com/products/mate80-white.png', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (20010, 10000, 'SKU20260002', '华为 Mate 80 512GB / 黑色', SHA2('容量=512GB|颜色=黑色', 256), 5499.00, 5799.00, '690000000002', 'https://example.com/products/mate80-black.png', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (20100, 10010, 'SKU20260003', 'Apple iPhone 17 256GB / 白色', SHA2('容量=256GB|颜色=白色', 256), 5299.00, 5599.00, '690000000003', 'https://example.com/products/iphone17-white.png', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (20110, 10010, 'SKU20260004', 'Apple iPhone 17 512GB / 黑色', SHA2('容量=512GB|颜色=黑色', 256), 5799.00, 6099.00, '690000000004', 'https://example.com/products/iphone17-black.png', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (20200, 10020, 'SKU20260005', '联想 ThinkBook 14 16GB+512GB / 深灰色', SHA2('配置=16GB+512GB|颜色=深灰色', 256), 4599.00, 4899.00, '690000000005', 'https://example.com/products/thinkbook14-grey.png', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (20300, 10030, 'SKU20260006', '索尼 WH-1000XM5 黑色', SHA2('颜色=黑色', 256), 2299.00, 2499.00, '690000000006', 'https://example.com/products/sony-xm5-black.png', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (20400, 10040, 'SKU20260007', '膳魔师真空保温杯 500ml / 白色', SHA2('容量=500ml|颜色=白色', 256), 129.00, 159.00, '690000000007', 'https://example.com/products/thermos-white.png', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (20410, 10040, 'SKU20260008', '膳魔师真空保温杯 750ml / 黑色', SHA2('容量=750ml|颜色=黑色', 256), 159.00, 189.00, '690000000008', 'https://example.com/products/thermos-black.png', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (20500, 10050, 'SKU20260009', '迪卡侬防滑瑜伽垫 6mm / 紫色', SHA2('厚度=6mm|颜色=紫色', 256), 89.00, 109.00, '690000000009', 'https://example.com/products/yoga-mat-purple.png', 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0);

INSERT INTO product_sku_spec (id, sku_id, spec_name, spec_value, sort) VALUES
    (30000, 20000, '容量', '256GB', 1),
    (30001, 20000, '颜色', '白色', 2),
    (30010, 20010, '容量', '512GB', 1),
    (30011, 20010, '颜色', '黑色', 2),
    (30100, 20100, '容量', '256GB', 1),
    (30101, 20100, '颜色', '白色', 2),
    (30110, 20110, '容量', '512GB', 1),
    (30111, 20110, '颜色', '黑色', 2),
    (30200, 20200, '配置', '16GB+512GB', 1),
    (30201, 20200, '颜色', '深灰色', 2),
    (30300, 20300, '颜色', '黑色', 1),
    (30400, 20400, '容量', '500ml', 1),
    (30401, 20400, '颜色', '白色', 2),
    (30410, 20410, '容量', '750ml', 1),
    (30411, 20410, '颜色', '黑色', 2),
    (30500, 20500, '厚度', '6mm', 1),
    (30501, 20500, '颜色', '紫色', 2);
