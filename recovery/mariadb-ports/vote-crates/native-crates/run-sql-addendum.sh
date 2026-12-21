# Source only after the disposable test database started. Never accepts a production URL.
set -euo pipefail
{
    echo 'USE keys_prod;'
    cat native-crates/virtual-open-lab.sql
    echo "INSERT INTO crate_world_epoch VALUES(1,'fixture-open-epoch-000001');"
    echo "INSERT INTO virtual_open_catalog VALUES ('gold','normal','minecraft:gold_ingot',2),('variant','normal','minecraft:iron_ingot',1);"
} | MYSQL_PWD="$admin" "$CLIENT" --no-defaults --protocol=tcp --host=localhost --port="$port" \
    --ssl-ca="$root/ca.pem" --ssl-verify-server-cert --user=fixture_admin
"$JAVA_HOME/bin/javac" --release 17 -Xlint:all -Werror -cp "$root/classes" -d "$root/classes" \
  native-crates/sql-test/dev/igs/recovery/OpenReservationChecks.java
FIX_KEYS="$keys" FIX_ADMIN="$admin" "$JAVA_HOME/bin/java" -cp "$root/classes:$MARIADB_CONNECTOR" \
  dev.igs.recovery.OpenReservationChecks "$port" "$root/ca.pem"
