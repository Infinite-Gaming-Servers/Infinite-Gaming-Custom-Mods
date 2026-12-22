-- Disposable lab augmentation only. Never apply to an existing player/vote database.
CREATE DATABASE igs_slot_custody_qa;
CREATE DATABASE igs_slot_authority_qa;
USE igs_slot_custody_qa;
SOURCE sql/baseline-install-keys.sql;
SOURCE sql/baseline-virtual-open-lab.sql;
INSERT INTO crate_realm VALUES(1,'isolated-slot-realm');
INSERT INTO crate_world_epoch VALUES(1,'isolated-forge119-custody-01');
INSERT INTO virtual_key_catalog VALUES('normal');
INSERT INTO virtual_open_catalog VALUES('gold','normal','minecraft:gold_ingot',2);
CREATE TABLE igs_slot_authority_qa.gate_epoch(
 singleton TINYINT PRIMARY KEY CHECK(singleton=1),
 realm VARBINARY(64) NOT NULL,epoch VARBINARY(96) NOT NULL,active TINYINT NOT NULL CHECK(active IN(0,1))
) ENGINE=InnoDB;
INSERT INTO igs_slot_authority_qa.gate_epoch VALUES(1,'isolated-slot-realm','isolated-forge119-custody-01',1);
CREATE TABLE igs_slot_authority_qa.slot_admission(
 attempt BINARY(16) PRIMARY KEY, binding BINARY(32) NOT NULL,
 UNIQUE(attempt,binding)
) ENGINE=InnoDB;
CREATE TABLE slot_reservation(
 attempt BINARY(16) PRIMARY KEY,owner BINARY(16) NOT NULL,
 generation BIGINT NOT NULL CHECK(generation>0),predecessor BINARY(16),
 realm VARBINARY(64) NOT NULL,epoch VARBINARY(96) NOT NULL,slot TINYINT NOT NULL CHECK(slot BETWEEN 0 AND 35),
 crate VARBINARY(64) NOT NULL,key_id VARBINARY(64) NOT NULL,item VARBINARY(193) NOT NULL,
 amount TINYINT NOT NULL CHECK(amount BETWEEN 1 AND 64),base BINARY(32) NOT NULL,lease_id BINARY(16) NOT NULL,
 binding BINARY(32) NOT NULL,
 UNIQUE(owner,generation),UNIQUE(attempt,binding),UNIQUE(attempt,binding,base),
 CHECK((generation=1 AND predecessor IS NULL) OR (generation>1 AND predecessor IS NOT NULL)),
 FOREIGN KEY(attempt) REFERENCES virtual_open_attempt(attempt_id),
 FOREIGN KEY(predecessor) REFERENCES slot_reservation(attempt),
 FOREIGN KEY(attempt,binding) REFERENCES igs_slot_authority_qa.slot_admission(attempt,binding)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.slot_observation(
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,
 primary_bytes BINARY(32) NOT NULL,backup_bytes BINARY(32) NOT NULL,
 UNIQUE(attempt,binding,primary_bytes,backup_bytes),
 CHECK(primary_bytes<>backup_bytes),
 FOREIGN KEY(attempt,binding,backup_bytes) REFERENCES igs_slot_custody_qa.slot_reservation(attempt,binding,base)
) ENGINE=InnoDB;
CREATE TABLE slot_receipt (
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,
 primary_bytes BINARY(32) NOT NULL,backup_bytes BINARY(32) NOT NULL,
 FOREIGN KEY(attempt,binding,primary_bytes,backup_bytes) REFERENCES igs_slot_authority_qa.slot_observation(attempt,binding,primary_bytes,backup_bytes)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.slot_receipt (
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,
 primary_bytes BINARY(32) NOT NULL,backup_bytes BINARY(32) NOT NULL,
 FOREIGN KEY(attempt,binding,primary_bytes,backup_bytes) REFERENCES igs_slot_authority_qa.slot_observation(attempt,binding,primary_bytes,backup_bytes)
) ENGINE=InnoDB;
