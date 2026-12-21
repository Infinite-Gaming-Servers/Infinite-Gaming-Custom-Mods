-- DBA runs once. Grant the runtime account SELECT, INSERT and UPDATE on these tables,
-- never DDL. Keep the lock and all SQL writes on one non-pooled JDBC session.
CREATE TABLE skillwork_world (
    world BINARY(16) PRIMARY KEY,
    revision BIGINT NOT NULL CHECK (revision >= 0)
) ENGINE=InnoDB;

CREATE TABLE skillwork_xp (
    world BINARY(16) NOT NULL,
    player BINARY(16) NOT NULL,
    skill SMALLINT NOT NULL CHECK (skill BETWEEN 1 AND 5),
    xp BIGINT NOT NULL CHECK (xp >= 0),
    PRIMARY KEY (world, player, skill),
    FOREIGN KEY (world) REFERENCES skillwork_world(world)
) ENGINE=InnoDB;

CREATE TABLE skillwork_receipt (
    world BINARY(16) NOT NULL,
    event BINARY(16) NOT NULL,
    player BINARY(16) NOT NULL,
    skill SMALLINT NOT NULL CHECK (skill BETWEEN 1 AND 5),
    delta BIGINT NOT NULL CHECK (delta > 0),
    applied_revision BIGINT NOT NULL CHECK (applied_revision > 0),
    PRIMARY KEY (world, event),
    FOREIGN KEY (world) REFERENCES skillwork_world(world)
) ENGINE=InnoDB;
