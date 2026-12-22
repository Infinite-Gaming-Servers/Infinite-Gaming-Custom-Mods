-- DBA only. Stop all vote and realm grant writers; apply once to each existing realm key schema.
-- A missing denomination intentionally has no foreign key to the key catalogue.
CREATE TABLE vote_missing_key_fence (
 delivery_id VARBINARY(128) PRIMARY KEY, player BINARY(16) NOT NULL,
 key_id VARBINARY(64) NOT NULL, quantity INT NOT NULL CHECK(quantity>0)
) ENGINE=InnoDB;
