CREATE DATABASE IF NOT EXISTS smart_product_catalog
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'catalog_app'@'%' IDENTIFIED BY 'Catalog@123456';
GRANT ALL PRIVILEGES ON smart_product_catalog.* TO 'catalog_app'@'%';

CREATE DATABASE IF NOT EXISTS smart_product_system
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'system_app'@'%' IDENTIFIED BY 'System@123456';
GRANT ALL PRIVILEGES ON smart_product_system.* TO 'system_app'@'%';

CREATE DATABASE IF NOT EXISTS smart_product_inventory
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'inventory_app'@'%' IDENTIFIED BY 'Inventory@123456';
GRANT ALL PRIVILEGES ON smart_product_inventory.* TO 'inventory_app'@'%';

CREATE DATABASE IF NOT EXISTS smart_product_member
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'member_app'@'%' IDENTIFIED BY 'Member@123456';
GRANT ALL PRIVILEGES ON smart_product_member.* TO 'member_app'@'%';

CREATE DATABASE IF NOT EXISTS smart_product_cart
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'cart_app'@'%' IDENTIFIED BY 'Cart@123456';
GRANT ALL PRIVILEGES ON smart_product_cart.* TO 'cart_app'@'%';

CREATE DATABASE IF NOT EXISTS smart_product_order
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'order_app'@'%' IDENTIFIED BY 'Order@123456';
GRANT ALL PRIVILEGES ON smart_product_order.* TO 'order_app'@'%';

FLUSH PRIVILEGES;
