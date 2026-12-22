-- Disposable two-schema test only. Never run on an existing installation.
USE igs_slot_custody_qa;
CREATE TABLE igs_slot_authority_qa.copied_open_request (
 attempt BINARY(16) PRIMARY KEY,owner BINARY(16) NOT NULL,binding BINARY(32) NOT NULL,UNIQUE(attempt,owner,binding),
 FOREIGN KEY(attempt,owner,binding) REFERENCES igs_slot_custody_qa.weighted_plan(attempt,owner,binding)
) ENGINE=InnoDB;
CREATE TABLE copied_open_hold(
 attempt BINARY(16) PRIMARY KEY,owner BINARY(16) NOT NULL,binding BINARY(32) NOT NULL,
 mode ENUM('ITEM','VIRTUAL') NOT NULL,digest BINARY(32) NOT NULL,price_id VARBINARY(32) NOT NULL,material VARBINARY(64) NOT NULL,
 take_n TINYINT NOT NULL,before_n TINYINT NOT NULL,debit_slot TINYINT NOT NULL,award_slot TINYINT NOT NULL CHECK(award_slot BETWEEN 0 AND 35),
 reward_item VARBINARY(64) NOT NULL,reward_n TINYINT NOT NULL CHECK(reward_n BETWEEN 1 AND 64),
 prior_bytes BINARY(32) NOT NULL,prior_slots BINARY(32) NOT NULL,after_slots BINARY(32) NOT NULL,realm VARBINARY(64) NOT NULL,epoch VARBINARY(96) NOT NULL,
 CHECK(award_slot<>debit_slot AND ((mode='ITEM' AND debit_slot BETWEEN 0 AND 35 AND take_n BETWEEN 1 AND before_n AND before_n<=64 AND material<>'')
 OR (mode='VIRTUAL' AND take_n=1 AND before_n=0 AND debit_slot=-1 AND material=''))),
 UNIQUE(attempt,owner,binding,prior_bytes),
 FOREIGN KEY(attempt,owner,binding) REFERENCES igs_slot_authority_qa.copied_open_request(attempt,owner,binding)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.copied_open_observed (
 attempt BINARY(16) PRIMARY KEY,owner BINARY(16) NOT NULL,binding BINARY(32) NOT NULL,prior_bytes BINARY(32) NOT NULL,after_bytes BINARY(32) NOT NULL,
 UNIQUE(attempt,owner,binding,prior_bytes,after_bytes),CHECK(prior_bytes<>after_bytes),
 FOREIGN KEY(attempt,owner,binding,prior_bytes) REFERENCES igs_slot_custody_qa.copied_open_hold(attempt,owner,binding,prior_bytes)
) ENGINE=InnoDB;
CREATE TABLE copied_open_receipt (
 attempt BINARY(16) PRIMARY KEY,owner BINARY(16) NOT NULL,binding BINARY(32) NOT NULL,prior_bytes BINARY(32) NOT NULL,after_bytes BINARY(32) NOT NULL,
 recorded_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 UNIQUE(attempt,owner,binding,prior_bytes,after_bytes),
 FOREIGN KEY(attempt,owner,binding,prior_bytes,after_bytes)
 REFERENCES igs_slot_authority_qa.copied_open_observed(attempt,owner,binding,prior_bytes,after_bytes)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.copied_open_receipt LIKE copied_open_receipt;
ALTER TABLE igs_slot_authority_qa.copied_open_receipt ADD FOREIGN KEY(attempt,owner,binding,prior_bytes,after_bytes)
 REFERENCES igs_slot_authority_qa.copied_open_observed(attempt,owner,binding,prior_bytes,after_bytes);

-- At most one child per paid opening. Existing read/insert roles cannot edit these rows.
CREATE TABLE copied_open_lineage(
 attempt BINARY(16) PRIMARY KEY,owner BINARY(16) NOT NULL,binding BINARY(32) NOT NULL,
 parent_id BINARY(16) NOT NULL UNIQUE,parent_binding BINARY(32) NOT NULL,parent_before BINARY(32) NOT NULL,parent_after BINARY(32) NOT NULL,
 depth SMALLINT NOT NULL CHECK(depth BETWEEN 2 AND 1024),ancestry MEDIUMBLOB NOT NULL,
 CHECK(OCTET_LENGTH(ancestry)=65*(depth-1)-1),UNIQUE(owner,depth),
 CHECK(attempt<>parent_id),
 FOREIGN KEY(attempt,owner,binding) REFERENCES weighted_plan(attempt,owner,binding),
 FOREIGN KEY(parent_id,owner,parent_binding,parent_before,parent_after) REFERENCES copied_open_receipt(attempt,owner,binding,prior_bytes,after_bytes),
 FOREIGN KEY(parent_id,owner,parent_binding,parent_before,parent_after) REFERENCES igs_slot_authority_qa.copied_open_receipt(attempt,owner,binding,prior_bytes,after_bytes)
) ENGINE=InnoDB;
