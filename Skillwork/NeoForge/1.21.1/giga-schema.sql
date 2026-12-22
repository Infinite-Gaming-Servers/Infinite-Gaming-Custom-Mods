-- SPDX-License-Identifier: GPL-3.0-only
-- Optional operator-installed Giga Drill cooldown, scoped by Skillwork world and player.
-- Runtime needs SELECT, INSERT and UPDATE on this exact table, no DDL and no DELETE.
CREATE TABLE skillwork_giga_dirt (
    world BINARY(16) NOT NULL,
    owner BINARY(16) NOT NULL,
    epoch BINARY(16) NOT NULL,
    started BIGINT NOT NULL CHECK(started > 0),
    active_until BIGINT NOT NULL CHECK(active_until BETWEEN started + 3000 AND started + 22000),
    cooldown_until BIGINT NOT NULL CHECK(cooldown_until = active_until + 240000),
    PRIMARY KEY (world,owner),
    FOREIGN KEY (world) REFERENCES skillwork_world(world)
) ENGINE=InnoDB;
