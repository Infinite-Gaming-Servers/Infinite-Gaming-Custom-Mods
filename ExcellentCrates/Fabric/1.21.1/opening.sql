-- Apply to the existing voting key schema using a migration account.
CREATE TABLE crate_order (
    request_id BINARY(16) PRIMARY KEY,
    player BINARY(16) NOT NULL,
    operation VARBINARY(128) NOT NULL,
    crate VARBINARY(32),
    outcome VARCHAR(4096) CHARACTER SET ascii NOT NULL,
    state ENUM('READY','ISSUING','DELIVERED','RESERVED') NOT NULL DEFAULT 'READY',
    attempt BINARY(16),
    created_at DATETIME(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    INDEX history(player,crate,created_at),
    INDEX inbox(player,state,created_at)
) ENGINE=InnoDB;
CREATE TABLE crate_voucher (
    serial BINARY(16) PRIMARY KEY,
    owner BINARY(16) NOT NULL,
    key_id VARBINARY(64) NOT NULL,
    issued_by BINARY(16) NOT NULL UNIQUE,
    spent_by BINARY(16) UNIQUE,
    FOREIGN KEY (issued_by) REFERENCES crate_order(request_id),
    FOREIGN KEY (spent_by) REFERENCES crate_order(request_id),
    FOREIGN KEY (key_id) REFERENCES virtual_key_catalog(key_id)
) ENGINE=InnoDB;
CREATE TABLE crate_progress (
    player BINARY(16) NOT NULL,
    crate VARBINARY(32) NOT NULL,
    total BIGINT NOT NULL CHECK(total>0),
    used_count INT NOT NULL CHECK(used_count>=0),
    expires DATETIME(6),
    PRIMARY KEY(player,crate)
) ENGINE=InnoDB;
