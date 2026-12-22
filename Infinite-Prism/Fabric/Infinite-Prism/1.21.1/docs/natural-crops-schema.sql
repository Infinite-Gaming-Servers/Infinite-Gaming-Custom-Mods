CREATE TABLE prism_crop_growth_v1 (
 event_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
 observation_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 scope_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 event_ms BIGINT NOT NULL,
 dimension VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 x INT NOT NULL,y INT NOT NULL,z INT NOT NULL,
 crop_kind ENUM('WHEAT','CARROTS','POTATOES') NOT NULL,
 old_age TINYINT UNSIGNED NOT NULL,new_age TINYINT UNSIGNED NOT NULL,
 CHECK(old_age<7 AND new_age=old_age+1),
 INDEX growth_scope_window(scope_id,dimension,event_ms,event_id)
) ENGINE=InnoDB;
