-- Migration account only. Retire the listed units on the old server before importing.
CREATE TABLE crate_imported_unit (
    legacy_unit BINARY(16) PRIMARY KEY,
    request_id BINARY(16) NOT NULL UNIQUE,
    imported_by VARCHAR(384) NOT NULL,
    imported_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (request_id) REFERENCES crate_order(request_id)
) ENGINE=InnoDB;

DELIMITER //
CREATE PROCEDURE crate_import_unit(
    IN expected_realm VARCHAR(128), IN legacy_uuid VARCHAR(64),
    IN owner_uuid VARCHAR(64), IN key_name VARCHAR(128)
)
SQL SECURITY INVOKER
BEGIN
    DECLARE realm_name VARCHAR(64);
    DECLARE prior BINARY(16);
    DECLARE unit_id BINARY(16);
    DECLARE owner_id BINARY(16);
    DECLARE new_order BINARY(16);
    DECLARE serial_id BINARY(16);
    DECLARE token_hex CHAR(32);
    DECLARE uuid_pattern VARCHAR(100) DEFAULT '^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$';
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;
    START TRANSACTION;
    SELECT realm INTO realm_name FROM crate_realm WHERE singleton=1 FOR UPDATE;
    IF expected_realm IS NULL OR realm_name IS NULL OR BINARY expected_realm <> BINARY realm_name
       OR legacy_uuid IS NULL OR owner_uuid IS NULL OR key_name IS NULL
       OR LENGTH(legacy_uuid)<>36 OR LENGTH(owner_uuid)<>36
       OR legacy_uuid NOT REGEXP uuid_pattern OR owner_uuid NOT REGEXP uuid_pattern
       OR BINARY key_name NOT REGEXP '^[a-z][a-z0-9_-]{0,31}$'
       OR NOT EXISTS(SELECT 1 FROM virtual_key_catalog WHERE key_id=BINARY key_name) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid import realm, unit, player or key';
    END IF;
    SET unit_id=UNHEX(REPLACE(legacy_uuid,'-','')),owner_id=UNHEX(REPLACE(owner_uuid,'-',''));
    SELECT request_id INTO prior FROM crate_imported_unit WHERE legacy_unit=unit_id;
    IF prior IS NOT NULL THEN
        IF NOT EXISTS(SELECT 1 FROM crate_voucher WHERE issued_by=prior AND owner=owner_id AND key_id=BINARY key_name) THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Conflicting legacy key assignment';
        END IF;
        SET new_order=prior;
    ELSE
        SET new_order=RANDOM_BYTES(16),serial_id=RANDOM_BYTES(16);
        SET token_hex=LOWER(HEX(serial_id));
        INSERT INTO crate_order(request_id,player,operation,outcome,created_at)
            VALUES(new_order,owner_id,CONCAT('import/',legacy_uuid),
                CONCAT('voucher/',key_name,'/',SUBSTR(token_hex,1,8),'-',SUBSTR(token_hex,9,4),'-',
                    SUBSTR(token_hex,13,4),'-',SUBSTR(token_hex,17,4),'-',SUBSTR(token_hex,21)),UTC_TIMESTAMP(6));
        INSERT INTO crate_voucher(serial,owner,key_id,issued_by) VALUES(serial_id,owner_id,key_name,new_order);
        INSERT INTO crate_imported_unit(legacy_unit,request_id,imported_by) VALUES(unit_id,new_order,USER());
    END IF;
    COMMIT;
    SELECT HEX(new_order) AS order_hex;
END//
DELIMITER ;
