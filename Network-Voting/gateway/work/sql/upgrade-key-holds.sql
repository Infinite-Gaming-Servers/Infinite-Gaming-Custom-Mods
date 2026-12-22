-- DBA only. Stop all vote gateway/bridge writers first. Existing ledger, same schema.
-- Apply once after backup; the existing delivery table must already be present.
CREATE TABLE vote_key_hold (
 delivery_id BINARY(16) PRIMARY KEY,
 reason ENUM('UNSUPPORTED_ID','MISSING_CATALOGUE_KEY','RECEIPT_CONFLICT') NOT NULL,
 held_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 CONSTRAINT vote_key_hold_delivery FOREIGN KEY(delivery_id) REFERENCES vote_delivery(id)
) ENGINE=InnoDB;
