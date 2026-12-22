-- Separate development schema addendum. Do not apply to a live crate database.
CREATE TABLE crate_world_epoch (
 singleton TINYINT PRIMARY KEY CHECK(singleton=1),
 epoch VARBINARY(96) NOT NULL
) ENGINE=InnoDB;
CREATE TABLE virtual_open_catalog (
 crate_id VARBINARY(64) PRIMARY KEY,
 key_id VARBINARY(64) NOT NULL,
 reward_item VARBINARY(193) NOT NULL,
 reward_count TINYINT NOT NULL CHECK(reward_count BETWEEN 1 AND 64),
 FOREIGN KEY(key_id) REFERENCES virtual_key_catalog(key_id)
) ENGINE=InnoDB;
CREATE TABLE virtual_open_attempt (
 attempt_id BINARY(16) PRIMARY KEY,
 player BINARY(16) NOT NULL,
 epoch VARBINARY(96) NOT NULL,
 crate_id VARBINARY(64) NOT NULL,
 key_id VARBINARY(64) NOT NULL,
 reward_item VARBINARY(193) NOT NULL,
 reward_count TINYINT NOT NULL CHECK(reward_count BETWEEN 1 AND 64),
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 KEY owner_debits(player,key_id),
 FOREIGN KEY(key_id) REFERENCES virtual_key_catalog(key_id)
) ENGINE=InnoDB;
-- No DONE flag or auto-refund path until a matched, coordinated save generation is verified.
