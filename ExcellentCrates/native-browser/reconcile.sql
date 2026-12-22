-- DBA-only procedure. No EXECUTE grant for the game account.
-- Stop all writers and check saved player data and transfers before resolving a delivery.
CREATE TABLE crate_reconciliation (
    attempt BINARY(16) PRIMARY KEY,
    request_id BINARY(16) NOT NULL,
    player BINARY(16) NOT NULL,
    previous_state VARCHAR(16) NOT NULL,
    decision ENUM('REQUEUE','CONFIRM') NOT NULL,
    evidence VARCHAR(255) NOT NULL,
    operator_account VARCHAR(384) NOT NULL,
    recorded_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (request_id) REFERENCES crate_order(request_id)
) ENGINE=InnoDB;

DELIMITER //
CREATE PROCEDURE crate_resolve(
    IN expected_realm VARCHAR(64), IN owner_id CHAR(36), IN order_id CHAR(36),
    IN claim_id CHAR(36), IN resolution VARCHAR(16), IN evidence_ref VARCHAR(255)
)
SQL SECURITY INVOKER
BEGIN
    DECLARE realm_name VARCHAR(64);
    DECLARE old_state VARCHAR(16);
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;
    START TRANSACTION;
    SELECT realm INTO realm_name FROM crate_realm WHERE singleton=1 FOR UPDATE;
    IF realm_name IS NULL OR expected_realm IS NULL OR BINARY realm_name <> BINARY expected_realm
        OR resolution IS NULL OR BINARY resolution NOT IN ('REQUEUE','CONFIRM')
        OR evidence_ref IS NULL OR CHAR_LENGTH(TRIM(evidence_ref)) < 8 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Check realm, decision and evidence reference';
    END IF;
    SELECT state INTO old_state FROM crate_order
        WHERE request_id=UNHEX(REPLACE(order_id,'-','')) AND player=UNHEX(REPLACE(owner_id,'-',''))
        AND attempt=UNHEX(REPLACE(claim_id,'-','')) FOR UPDATE;
    IF old_state IS NULL OR old_state NOT IN ('ISSUING','DELIVERED')
        OR (old_state='DELIVERED' AND resolution='CONFIRM') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Wrong owner, order, attempt or state';
    END IF;
    INSERT INTO crate_reconciliation(attempt,request_id,player,previous_state,decision,evidence,operator_account)
        VALUES(UNHEX(REPLACE(claim_id,'-','')),UNHEX(REPLACE(order_id,'-','')),
               UNHEX(REPLACE(owner_id,'-','')),old_state,resolution,evidence_ref,USER());
    UPDATE crate_order SET state=IF(resolution='CONFIRM','DELIVERED','READY')
        WHERE request_id=UNHEX(REPLACE(order_id,'-',''));
    COMMIT;
END//
DELIMITER ;
