-- Optional DBA-provisioned issuance side table. Runtime does not alter existing schemas.
CREATE TABLE skillwork_repair_issue (
    world BINARY(16) NOT NULL,
    issue BINARY(16) NOT NULL,
    owner BINARY(16) NOT NULL,
    PRIMARY KEY(world,issue),
    FOREIGN KEY(world) REFERENCES skillwork_world(world)
) ENGINE=InnoDB;
