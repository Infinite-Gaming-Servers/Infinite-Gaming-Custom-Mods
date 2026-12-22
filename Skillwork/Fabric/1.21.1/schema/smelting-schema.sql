-- Optional admin provisioned side ledger. One writer session, no DDL at runtime.
CREATE TABLE skillwork_smelting (
    world BINARY(16) NOT NULL,
    event BINARY(16) NOT NULL,
    owner BINARY(16) NOT NULL,
    dimension VARBINARY(128) NOT NULL,
    site BIGINT NOT NULL,
    roll SMALLINT NOT NULL CHECK (roll >= 0 AND roll < 1000),
    spent TINYINT NOT NULL DEFAULT 0 CHECK (spent IN (0,1)),
    PRIMARY KEY(world,event),
    FOREIGN KEY(world) REFERENCES skillwork_world(world)
) ENGINE=InnoDB;
