-- DBA only. This is a separate schema and runtime principal from Crates.
CREATE TABLE vote_scope (singleton TINYINT PRIMARY KEY CHECK(singleton=1), network VARBINARY(64) NOT NULL) ENGINE=InnoDB;
CREATE TABLE vote_delivery (
 id BINARY(16) PRIMARY KEY, service VARBINARY(64) NOT NULL, account VARBINARY(32) NOT NULL,
 voted_at_ms BIGINT NOT NULL, player BINARY(16) NOT NULL, destination VARBINARY(64) NOT NULL,
 key_id VARBINARY(64) NOT NULL, quantity INT NOT NULL CHECK(quantity > 0),
 lease_token BINARY(16), lease_until DATETIME(6), delivered_at DATETIME(6),
 UNIQUE KEY original_vote(service,account,voted_at_ms),
 KEY next_for_player(player,destination,delivered_at,lease_until,voted_at_ms,id)
) ENGINE=InnoDB;
