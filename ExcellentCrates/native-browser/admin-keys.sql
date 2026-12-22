-- Apply once to the existing realm key schema using a migration account.
CREATE TABLE crate_admin_receipt (
    request_id BINARY(16) PRIMARY KEY,
    actor BINARY(16) NOT NULL,
    player BINARY(16) NOT NULL,
    key_id VARBINARY(64) NOT NULL,
    delta INT NOT NULL CHECK (delta <> 0 AND delta BETWEEN -1000000 AND 1000000),
    result INT NOT NULL CHECK (result >= 0),
    recorded_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (key_id) REFERENCES virtual_key_catalog(key_id)
) ENGINE=InnoDB;
