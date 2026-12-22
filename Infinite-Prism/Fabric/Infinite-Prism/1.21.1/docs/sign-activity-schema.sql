CREATE TABLE prism_sign_edits_v1 (
 event_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
 observation_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 scope_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 event_ms BIGINT NOT NULL,
 dimension VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 x INT NOT NULL, y INT NOT NULL, z INT NOT NULL,
 actor_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 sign_side ENUM('FRONT','BACK') NOT NULL,
 CHECK (scope_id REGEXP '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$')
) ENGINE=InnoDB;
