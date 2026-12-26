INSERT INTO product_spu (
    id, spu_no, category_id, brand_id, name, sub_title, main_image, detail_html,
    status, published_at, created_at, created_by, updated_at, updated_by, version, deleted
) VALUES
    (10000, 'SPU20260001', 1110, 200, '华为 Mate 80', '新一代旗舰智能手机', 'https://example.com/products/mate80.png', '<p>华为 Mate 系列旗舰手机商品详情。</p>', 'DRAFT', NULL, NOW(6), 0, NOW(6), 0, 0, 0),
    (10010, 'SPU20260002', 1110, 100, 'Apple iPhone 17', '轻薄设计与高性能芯片', 'https://example.com/products/iphone17.png', '<p>iPhone 17 商品详情。</p>', 'DRAFT', NULL, NOW(6), 0, NOW(6), 0, 0, 0),
    (10020, 'SPU20260003', 1210, 500, '联想 ThinkBook 14', '轻薄商务办公笔记本电脑', 'https://example.com/products/thinkbook14.png', '<p>ThinkBook 14 商品详情。</p>', 'DRAFT', NULL, NOW(6), 0, NOW(6), 0, 0, 0),
    (10030, 'SPU20260004', 1310, 600, '索尼 WH-1000XM5', '无线降噪头戴式耳机', 'https://example.com/products/sony-xm5.png', '<p>索尼无线降噪耳机商品详情。</p>', 'DRAFT', NULL, NOW(6), 0, NOW(6), 0, 0, 0),
    (10040, 'SPU20260005', 2110, 700, '膳魔师真空保温杯', '便携保温，适合日常通勤', 'https://example.com/products/thermos.png', '<p>膳魔师保温杯商品详情。</p>', 'DRAFT', NULL, NOW(6), 0, NOW(6), 0, 0, 0),
    (10050, 'SPU20260006', 3110, 1000, '迪卡侬防滑瑜伽垫', '居家健身防滑瑜伽垫', 'https://example.com/products/yoga-mat.png', '<p>迪卡侬瑜伽垫商品详情。</p>', 'DRAFT', NULL, NOW(6), 0, NOW(6), 0, 0, 0);
