CREATE TABLE prism_snow_form_v1 (
 event_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
 observation_id CHAR(36) NOT NULL UNIQUE,
 scope_id CHAR(36) NOT NULL,
 event_ms BIGINT NOT NULL,
 dimension VARCHAR(128) NOT NULL,
 x INT NOT NULL,y INT NOT NULL,z INT NOT NULL,
 biome_key VARCHAR(128) NOT NULL CHECK (biome_key='minecraft:snowy_plains')
) ENGINE=InnoDB;
