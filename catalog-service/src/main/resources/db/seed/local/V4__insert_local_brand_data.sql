INSERT INTO product_brand (
    id, name, english_name, logo_url, first_letter, description, sort, status,
    created_at, created_by, updated_at, updated_by, version, deleted
) VALUES
    (100, '苹果', 'Apple', 'https://example.com/brands/apple.png', 'A', '消费电子与智能设备品牌', 10, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (200, '华为', 'HUAWEI', 'https://example.com/brands/huawei.png', 'H', '信息与通信技术品牌', 20, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (300, '小米', 'Xiaomi', 'https://example.com/brands/xiaomi.png', 'X', '智能手机与智能家居品牌', 30, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (400, '戴尔', 'Dell', 'https://example.com/brands/dell.png', 'D', '电脑与办公设备品牌', 40, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (500, '联想', 'Lenovo', 'https://example.com/brands/lenovo.png', 'L', '个人电脑与智能设备品牌', 50, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (600, '索尼', 'Sony', 'https://example.com/brands/sony.png', 'S', '影音娱乐与电子产品品牌', 60, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (700, '膳魔师', 'THERMOS', 'https://example.com/brands/thermos.png', 'T', '保温容器与家居用品品牌', 70, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (800, '乐扣乐扣', 'LOCK&LOCK', 'https://example.com/brands/locklock.png', 'L', '厨房与家居生活用品品牌', 80, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (900, '耐克', 'Nike', 'https://example.com/brands/nike.png', 'N', '运动鞋服与运动装备品牌', 90, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0),
    (1000, '迪卡侬', 'Decathlon', 'https://example.com/brands/decathlon.png', 'D', '综合运动用品品牌', 100, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0);
