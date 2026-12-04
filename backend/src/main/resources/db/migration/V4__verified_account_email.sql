CREATE TABLE account_email (
    user_id BIGINT NOT NULL PRIMARY KEY,
    address VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    binding_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    verified_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_account_email_address (address)
) ENGINE=InnoDB;
