#!/bin/sh
set -eu

: "${CATALOG_APP_PASSWORD:=Catalog@123456}"
: "${SYSTEM_APP_PASSWORD:=System@123456}"
: "${INVENTORY_APP_PASSWORD:=Inventory@123456}"
: "${ORDER_APP_PASSWORD:=Order@123456}"
: "${READONLY_APP_PASSWORD:=Readonly@123456}"
: "${REPL_PASSWORD:=Repl@123456}"

escape_literal() {
    printf '%s' "$1" | sed "s/'/''/g"
}

create_app_user() {
    user=$1
    password=$2
    database=$3
    escaped_user=$(escape_literal "$user")
    escaped_password=$(escape_literal "$password")
    mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "CREATE USER IF NOT EXISTS '${escaped_user}'@'%' IDENTIFIED BY '${escaped_password}'; ALTER USER '${escaped_user}'@'%' IDENTIFIED BY '${escaped_password}'; GRANT ALL PRIVILEGES ON \`${database}\`.* TO '${escaped_user}'@'%';"
}

create_app_user catalog_app "$CATALOG_APP_PASSWORD" smart_product_catalog
create_app_user system_app "$SYSTEM_APP_PASSWORD" smart_product_system
create_app_user inventory_app "$INVENTORY_APP_PASSWORD" smart_product_inventory
create_app_user order_app "$ORDER_APP_PASSWORD" smart_product_order

escaped_readonly_password=$(escape_literal "$READONLY_APP_PASSWORD")
mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "CREATE USER IF NOT EXISTS 'readonly_app'@'%' IDENTIFIED BY '${escaped_readonly_password}'; ALTER USER 'readonly_app'@'%' IDENTIFIED BY '${escaped_readonly_password}'; GRANT SELECT, SHOW REPLICA STATUS ON *.* TO 'readonly_app'@'%';"

escaped_repl_password=$(escape_literal "$REPL_PASSWORD")
mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "CREATE USER IF NOT EXISTS 'repl'@'%' IDENTIFIED BY '${escaped_repl_password}'; ALTER USER 'repl'@'%' IDENTIFIED BY '${escaped_repl_password}'; GRANT REPLICATION SLAVE ON *.* TO 'repl'@'%'; FLUSH PRIVILEGES;"
