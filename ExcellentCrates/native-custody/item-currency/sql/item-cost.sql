-- Disposable isolated fixture only. No live server migration.
USE igs_slot_custody_qa;
ALTER TABLE weighted_plan ADD UNIQUE(attempt,owner,binding);
-- Separate source shape for an independently reviewed item currency. No virtual balance join or stock mutation.
CREATE SQL SECURITY INVOKER VIEW copied_item_authority AS
 SELECT a.owner,g.realm,g.epoch,x.digest FROM igs_slot_authority_qa.weight_identity a
 CROSS JOIN igs_slot_authority_qa.weight_catalog x CROSS JOIN igs_slot_authority_qa.gate_epoch g
 JOIN crate_realm realm ON realm.singleton=1 AND realm.realm=g.realm
 JOIN crate_world_epoch epoch ON epoch.singleton=1 AND epoch.epoch=g.epoch
 WHERE x.singleton=1 AND g.singleton=1 AND g.active=1;
CREATE TABLE copied_item_terms (
 attempt BINARY(16) PRIMARY KEY,owner BINARY(16) NOT NULL,binding BINARY(32) NOT NULL,
 crate_id VARBINARY(32) NOT NULL,currency_id VARBINARY(32) NOT NULL,material VARBINARY(64) NOT NULL,
 cost TINYINT NOT NULL CHECK(cost BETWEEN 1 AND 64),digest BINARY(32) NOT NULL,
 reward VARBINARY(32) NOT NULL,rarity VARBINARY(32) NOT NULL,item VARBINARY(64) NOT NULL,
 quantity TINYINT NOT NULL CHECK(quantity BETWEEN 1 AND 64),before_count TINYINT NOT NULL CHECK(before_count BETWEEN cost AND 64),
 prior_slots BINARY(32) NOT NULL,projected BINARY(32) NOT NULL,
 FOREIGN KEY(attempt,owner,binding) REFERENCES weighted_plan(attempt,owner,binding)
) ENGINE=InnoDB;
