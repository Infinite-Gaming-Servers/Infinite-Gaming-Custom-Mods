-- Install in a dedicated, empty MariaDB schema as a DBA. Runtime only needs SELECT, INSERT, UPDATE.
-- Scope is pinned by the operator before startup, not inferred from an incoming vote.
CREATE TABLE crate_realm (singleton TINYINT PRIMARY KEY CHECK(singleton = 1), realm VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL) ENGINE=InnoDB;
CREATE TABLE virtual_key_catalog (key_id VARBINARY(64) PRIMARY KEY) ENGINE=InnoDB;
CREATE TABLE virtual_key_balance (
 player BINARY(16) NOT NULL, key_id VARBINARY(64) NOT NULL, quantity BIGINT NOT NULL CHECK(quantity BETWEEN 1 AND 2147483647),
 PRIMARY KEY(player,key_id), FOREIGN KEY(key_id) REFERENCES virtual_key_catalog(key_id)
) ENGINE=InnoDB;
CREATE TABLE vote_key_receipt (
 delivery_id VARBINARY(128) PRIMARY KEY, player BINARY(16) NOT NULL, key_id VARBINARY(64) NOT NULL,
 quantity INT NOT NULL CHECK(quantity > 0), FOREIGN KEY(key_id) REFERENCES virtual_key_catalog(key_id)
) ENGINE=InnoDB;

CREATE TABLE vote_missing_key_fence (
 delivery_id VARBINARY(128) PRIMARY KEY, player BINARY(16) NOT NULL,
 key_id VARBINARY(64) NOT NULL, quantity INT NOT NULL CHECK(quantity>0)
) ENGINE=InnoDB;
