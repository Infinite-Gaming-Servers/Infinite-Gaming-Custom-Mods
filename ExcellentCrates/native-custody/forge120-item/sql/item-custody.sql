-- Isolated additive native item custody schema. No economy, balance grant or live importer.
USE igs_slot_custody_qa;
CREATE TABLE igs_slot_authority_qa.item_admit(
 attempt BINARY(16) PRIMARY KEY, binding BINARY(32) NOT NULL,
 UNIQUE(attempt,binding)
) ENGINE=InnoDB;
CREATE TABLE item_intent(
 attempt BINARY(16) PRIMARY KEY,owner BINARY(16) NOT NULL UNIQUE,
 realm VARBINARY(64) NOT NULL,epoch VARBINARY(96) NOT NULL,
 generation TINYINT NOT NULL CHECK(generation=1),
 debit_slot TINYINT NOT NULL CHECK(debit_slot=0),award_slot TINYINT NOT NULL CHECK(award_slot=2),
 cost_item VARBINARY(32) NOT NULL CHECK(cost_item='minecraft:iron_ingot'),
 cost_quantity TINYINT NOT NULL CHECK(cost_quantity=3),starting_count TINYINT NOT NULL CHECK(starting_count BETWEEN 3 AND 64),
 reward_item VARBINARY(32) NOT NULL CHECK(reward_item='minecraft:gold_ingot'),
 reward_quantity TINYINT NOT NULL CHECK(reward_quantity=2),
 base BINARY(32) NOT NULL,others BINARY(32) NOT NULL,lease_id BINARY(16) NOT NULL,binding BINARY(32) NOT NULL,
 UNIQUE(attempt,binding,base),
 FOREIGN KEY(attempt,binding) REFERENCES igs_slot_authority_qa.item_admit(attempt,binding)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.item_observed(
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,
 primary_bytes BINARY(32) NOT NULL, backup_bytes BINARY(32) NOT NULL,
 CHECK(primary_bytes<>backup_bytes),
 UNIQUE(attempt,binding,primary_bytes,backup_bytes),
 FOREIGN KEY(attempt,binding,backup_bytes) REFERENCES igs_slot_custody_qa.item_intent(attempt,binding,base)
) ENGINE=InnoDB;
CREATE TABLE item_receipt(
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,
 primary_bytes BINARY(32) NOT NULL,backup_bytes BINARY(32) NOT NULL,
 FOREIGN KEY(attempt,binding,primary_bytes,backup_bytes) REFERENCES igs_slot_authority_qa.item_observed(attempt,binding,primary_bytes,backup_bytes)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.item_receipt(
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,
 primary_bytes BINARY(32) NOT NULL,backup_bytes BINARY(32) NOT NULL,
 FOREIGN KEY(attempt,binding,primary_bytes,backup_bytes) REFERENCES igs_slot_authority_qa.item_observed(attempt,binding,primary_bytes,backup_bytes)
) ENGINE=InnoDB;
