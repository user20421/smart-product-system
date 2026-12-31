import os
import subprocess
import sys


CONTAINER = os.environ.get('DEV_DATA_MYSQL_CONTAINER', 'smart-product-mysql')
PASSWORD = os.environ.get('DEV_DATA_MYSQL_PASSWORD', 'Root@123456')

SQL = r'''
USE smart_product_catalog;
INSERT INTO product_category (id,parent_id,name,level,path,sort,status,created_at,created_by,updated_at,updated_by,version,deleted) VALUES
(1110,0,'手机数码',1,'/1110',0,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(1210,0,'电脑办公',1,'/1210',1,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(1310,0,'影音配件',1,'/1310',2,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(2110,0,'生活家居',1,'/2110',3,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(3110,0,'运动户外',1,'/3110',4,'ENABLED',NOW(6),0,NOW(6),0,0,0)
ON DUPLICATE KEY UPDATE id=id;

INSERT INTO product_brand (id,name,english_name,logo_url,first_letter,description,sort,status,created_at,created_by,updated_at,updated_by,version,deleted) VALUES
(100,'苹果','Apple',NULL,'A','验收品牌',0,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(200,'华为','Huawei',NULL,'H','验收品牌',1,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(300,'小米','Xiaomi',NULL,'X','验收品牌',2,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(400,'戴尔','Dell',NULL,'D','验收品牌',3,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(500,'联想','Lenovo',NULL,'L','验收品牌',4,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(600,'索尼','Sony',NULL,'S','验收品牌',5,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(700,'膳魔师','Thermos',NULL,'T','验收品牌',6,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(800,'乐扣乐扣','Lock&Lock',NULL,'L','验收品牌',7,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(900,'耐克','Nike',NULL,'N','验收品牌',8,'ENABLED',NOW(6),0,NOW(6),0,0,0),
(1000,'迪卡侬','Decathlon',NULL,'D','验收品牌',9,'ENABLED',NOW(6),0,NOW(6),0,0,0)
ON DUPLICATE KEY UPDATE id=id;

USE smart_product_inventory;
INSERT INTO warehouse (id,code,name,status,created_at,created_by,updated_at,updated_by,version,deleted)
VALUES (1,'VALIDATION','验收仓库','ENABLED',NOW(6),0,NOW(6),0,0,0)
ON DUPLICATE KEY UPDATE id=id;

USE smart_product_catalog;
INSERT INTO product_spu (
    id, spu_no, category_id, brand_id, name, sub_title, main_image, detail_html,
    status, published_at, created_at, created_by, updated_at, updated_by, version, deleted
) VALUES (
    990000, 'LOAD-SPU', 1110, 200, '华为 Mate 80', '仅用于验收', NULL,
    '<p>验收商品</p>', 'ON_SHELF', NOW(6), NOW(6), 0, NOW(6), 0, 0, 0
) ON DUPLICATE KEY UPDATE id=id;
INSERT INTO product_sku (
    id, spu_id, sku_no, sku_name, spec_fingerprint, price, market_price, barcode,
    image_url, status, created_at, created_by, updated_at, updated_by, version, deleted
) VALUES (
    990001, 990000, 'LOAD-SKU', '华为 Mate 80 标准版', SHA2('验收规格', 256),
    100.00, 120.00, 'LOAD-BARCODE', NULL, 'ENABLED', NOW(6), 0, NOW(6), 0, 0, 0
) ON DUPLICATE KEY UPDATE id=id;
INSERT INTO product_sku_spec (id, sku_id, spec_name, spec_value, sort)
VALUES (990001, 990001, '版本', '标准版', 1) ON DUPLICATE KEY UPDATE id=id;

USE smart_product_inventory;
INSERT INTO inventory_stock (
    id, warehouse_id, sku_id, available_qty, locked_qty,
    created_at, created_by, updated_at, updated_by, version, deleted
) VALUES (
    990001, 1, 990001, 100000, 0, NOW(6), 0, NOW(6), 0, 0, 0
) ON DUPLICATE KEY UPDATE id=id;

USE smart_product_system;
INSERT INTO sys_user (id,username,password_hash,nickname,status,created_at,created_by,updated_at,updated_by,version,deleted)
VALUES (1,'admin','$2a$10$EMRpbsMCrk71H4FaAebUBeMK3JcpiqbuyS0dyjQhvw5RK0lAtzNg2','系统管理员','ENABLED',NOW(6),0,NOW(6),0,0,0)
ON DUPLICATE KEY UPDATE id=id;
INSERT INTO sys_role (id,code,name,description,status,created_at,created_by,updated_at,updated_by,version,deleted)
VALUES (1,'ROLE_ADMIN','系统管理员','拥有全部后台权限','ENABLED',NOW(6),0,NOW(6),0,0,0)
ON DUPLICATE KEY UPDATE id=id;
INSERT INTO sys_permission (id,parent_id,code,name,type,path,sort,status,created_at,created_by,updated_at,updated_by,version,deleted)
VALUES (1,0,'*','全部权限','API','/**',0,'ENABLED',NOW(6),0,NOW(6),0,0,0)
ON DUPLICATE KEY UPDATE id=id;
INSERT INTO sys_user_role (id,user_id,role_id) VALUES (1,1,1) ON DUPLICATE KEY UPDATE id=id;
INSERT INTO sys_role_permission (id,role_id,permission_id) VALUES (1,1,1) ON DUPLICATE KEY UPDATE id=id;
'''


def main():
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    command = [
        'docker', 'exec', '-i', '-e', f'MYSQL_PWD={PASSWORD}', CONTAINER,
        'mysql', '-uroot', '--default-character-set=utf8mb4', '--batch', '--raw',
    ]
    subprocess.run(command, check=True, input=SQL.encode('utf-8'))
    print('验收基础数据已准备完成')


if __name__ == '__main__':
    main()
