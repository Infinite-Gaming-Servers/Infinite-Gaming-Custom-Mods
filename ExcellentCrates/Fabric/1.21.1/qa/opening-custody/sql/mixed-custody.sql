-- Isolated all-three fixture only. Never apply as a deployment/migration schema.
USE igs_slot_custody_qa;
CREATE TABLE igs_slot_authority_qa.mixed_issuer(
 serial BINARY(16) PRIMARY KEY,owner BINARY(16) NOT NULL,realm VARBINARY(64) NOT NULL,epoch VARBINARY(96) NOT NULL,
 key_slot TINYINT NOT NULL CHECK(key_slot=3),category VARBINARY(48) NOT NULL CHECK(category='fixture-issued-gold'),
 carrier VARBINARY(48) NOT NULL CHECK(carrier='minecraft:trial_key'),
 wire_format VARBINARY(48) NOT NULL CHECK(wire_format='igs.fixture.issued.v1'),
 origin VARBINARY(48) NOT NULL CHECK(origin='PRIVATE_FIXTURE_SERVER'),
 UNIQUE(serial,owner,realm,epoch,key_slot)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.mixed_admit(
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,UNIQUE(attempt,binding)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.weight_catalog(
 singleton TINYINT PRIMARY KEY CHECK(singleton=1),digest BINARY(32) NOT NULL
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.weight_identity(
 owner BINARY(16) PRIMARY KEY,grants VARBINARY(256) NOT NULL
) ENGINE=InnoDB;
CREATE TABLE weighted_plan(
 attempt BINARY(16) PRIMARY KEY,owner BINARY(16) NOT NULL,generation BIGINT NOT NULL,
 scope_hash BINARY(32) NOT NULL,pin VARBINARY(384) NOT NULL,binding BINARY(32) NOT NULL,
 UNIQUE(owner,generation),UNIQUE(attempt,binding)
) ENGINE=InnoDB;
CREATE TABLE mixed_intent(
 attempt BINARY(16) PRIMARY KEY,owner BINARY(16) NOT NULL,serial BINARY(16) UNIQUE,prior BINARY(16),
 realm VARBINARY(64) NOT NULL,epoch VARBINARY(96) NOT NULL,generation BIGINT NOT NULL CHECK(generation>=1),
 mode VARBINARY(16) NOT NULL,debit_slot TINYINT NOT NULL,award_slot TINYINT NOT NULL CHECK(award_slot BETWEEN 0 AND 35),
 start_count TINYINT NOT NULL,reward_item VARBINARY(48) NOT NULL CHECK(reward_item IN('minecraft:gold_ingot','minecraft:diamond','minecraft:emerald')),
 reward_quantity TINYINT NOT NULL CHECK(reward_quantity BETWEEN 1 AND 64),reward_name VARBINARY(32) NOT NULL,pin VARBINARY(384) NOT NULL,
 base BINARY(32) NOT NULL,others BINARY(32) NOT NULL,lease_id BINARY(16) NOT NULL,binding BINARY(32) NOT NULL,
 UNIQUE(owner,generation),UNIQUE(attempt,binding,base),INDEX owner_reward(owner,reward_name,generation),
 CHECK((generation=1 AND prior IS NULL) OR (generation>1 AND prior IS NOT NULL)),
 CHECK((mode='FREE_VIRTUAL' AND serial IS NULL AND debit_slot=-1 AND start_count=0)
    OR (mode='ITEM_COST' AND serial IS NULL AND debit_slot=0 AND start_count BETWEEN 3 AND 64 AND award_slot<>debit_slot)
    OR (mode='ISSUED_KEY' AND serial IS NOT NULL AND debit_slot=3 AND start_count=1 AND award_slot<>debit_slot)),
 FOREIGN KEY(prior) REFERENCES mixed_intent(attempt),
 FOREIGN KEY(attempt,binding) REFERENCES igs_slot_authority_qa.mixed_admit(attempt,binding),
 FOREIGN KEY(attempt,binding) REFERENCES weighted_plan(attempt,binding),
 FOREIGN KEY(serial,owner,realm,epoch,debit_slot) REFERENCES igs_slot_authority_qa.mixed_issuer(serial,owner,realm,epoch,key_slot)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.mixed_observed(
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,primary_bytes BINARY(32) NOT NULL,backup_bytes BINARY(32) NOT NULL,
 CHECK(primary_bytes<>backup_bytes),UNIQUE(attempt,binding,primary_bytes,backup_bytes),
 FOREIGN KEY(attempt,binding,backup_bytes) REFERENCES igs_slot_custody_qa.mixed_intent(attempt,binding,base)
) ENGINE=InnoDB;
CREATE TABLE mixed_receipt(
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,primary_bytes BINARY(32) NOT NULL,backup_bytes BINARY(32) NOT NULL,
 finished BIGINT NOT NULL CHECK(finished>0),daily_until BIGINT NOT NULL CHECK(daily_until>=0),
 FOREIGN KEY(attempt,binding,primary_bytes,backup_bytes) REFERENCES igs_slot_authority_qa.mixed_observed(attempt,binding,primary_bytes,backup_bytes)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.mixed_receipt(
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,primary_bytes BINARY(32) NOT NULL,backup_bytes BINARY(32) NOT NULL,
 finished BIGINT NOT NULL CHECK(finished>0),daily_until BIGINT NOT NULL CHECK(daily_until>=0),
 FOREIGN KEY(attempt,binding,primary_bytes,backup_bytes) REFERENCES igs_slot_authority_qa.mixed_observed(attempt,binding,primary_bytes,backup_bytes)
) ENGINE=InnoDB;
-- Separate synthetic owner transfer. Each stage is immutable and references both real observed receipt copies.
ALTER TABLE mixed_receipt ADD UNIQUE(attempt,binding,primary_bytes,backup_bytes);
ALTER TABLE igs_slot_authority_qa.mixed_receipt ADD UNIQUE(attempt,binding,primary_bytes,backup_bytes);
CREATE TABLE igs_slot_authority_qa.stock_ticket(
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,root_primary BINARY(32) NOT NULL,root_backup BINARY(32) NOT NULL,
 old_session BINARY(16) NOT NULL,next_session BINARY(16) NOT NULL,planned BINARY(32) NOT NULL,
 CHECK(old_session<>next_session AND planned<>root_primary AND planned<>root_backup),
 UNIQUE(attempt,binding,root_primary,root_backup,old_session,next_session,planned),
 FOREIGN KEY(attempt,binding,root_primary,root_backup) REFERENCES igs_slot_custody_qa.mixed_receipt(attempt,binding,primary_bytes,backup_bytes),
 FOREIGN KEY(attempt,binding,root_primary,root_backup) REFERENCES igs_slot_authority_qa.mixed_receipt(attempt,binding,primary_bytes,backup_bytes)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.stock_release(
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,root_primary BINARY(32) NOT NULL,root_backup BINARY(32) NOT NULL,
 old_session BINARY(16) NOT NULL,next_session BINARY(16) NOT NULL,planned BINARY(32) NOT NULL,
 UNIQUE(attempt,binding,root_primary,root_backup,old_session,next_session,planned),
 FOREIGN KEY(attempt,binding,root_primary,root_backup,old_session,next_session,planned)
   REFERENCES igs_slot_authority_qa.stock_ticket(attempt,binding,root_primary,root_backup,old_session,next_session,planned)
) ENGINE=InnoDB;
CREATE TABLE igs_slot_authority_qa.stock_exit_seen(
 attempt BINARY(16) PRIMARY KEY,binding BINARY(32) NOT NULL,root_primary BINARY(32) NOT NULL,root_backup BINARY(32) NOT NULL,
 old_session BINARY(16) NOT NULL,next_session BINARY(16) NOT NULL,planned BINARY(32) NOT NULL,exit_primary BINARY(32) NOT NULL,
 CHECK(exit_primary<>planned AND exit_primary<>root_primary AND exit_primary<>root_backup),
 FOREIGN KEY(attempt,binding,root_primary,root_backup,old_session,next_session,planned)
   REFERENCES igs_slot_authority_qa.stock_release(attempt,binding,root_primary,root_backup,old_session,next_session,planned)
) ENGINE=InnoDB;
