-- Select an empty database before running this MySQL schema.
-- The application supplies all date and time values in UTC.

CREATE TABLE account (
    id BIGINT NOT NULL AUTO_INCREMENT,
    account_name VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    account_name_key VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin
        GENERATED ALWAYS AS (LOWER(account_name)) VIRTUAL,
    password_hash VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    failed_login_count TINYINT UNSIGNED NOT NULL DEFAULT 0,
    locked_until DATETIME(6) NULL,
    cancelled_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_account_name UNIQUE (account_name_key),
    CONSTRAINT chk_account_name_length CHECK (CHAR_LENGTH(account_name) >= 4),
    CONSTRAINT chk_account_password_hash CHECK (CHAR_LENGTH(password_hash) > 0),
    CONSTRAINT chk_account_login_lock CHECK (
        (failed_login_count BETWEEN 0 AND 4 AND locked_until IS NULL)
        OR (failed_login_count = 5 AND locked_until IS NOT NULL)
    ),
    KEY idx_account_cancelled (cancelled_at, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_bin;

CREATE TABLE login_session (
    id BIGINT NOT NULL AUTO_INCREMENT,
    account_id BIGINT NOT NULL,
    session_token_id BINARY(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_login_session_token_id UNIQUE (session_token_id),
    CONSTRAINT chk_login_session_expiry CHECK (expires_at > created_at),
    KEY idx_login_session_account (account_id, revoked_at),
    KEY idx_login_session_expires (expires_at, id),
    KEY idx_login_session_revoked (revoked_at, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_bin;

CREATE TABLE ledger (
    id BIGINT NOT NULL AUTO_INCREMENT,
    account_id BIGINT NOT NULL,
    name VARCHAR(12) NOT NULL,
    name_key VARCHAR(12) GENERATED ALWAYS AS (LOWER(name)) VIRTUAL,
    deleted_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_ledger_account_name UNIQUE (account_id, name_key),
    CONSTRAINT chk_ledger_name_length CHECK (CHAR_LENGTH(name) > 0),
    KEY idx_ledger_account_deleted_created (account_id, deleted_at, created_at DESC, id DESC),
    KEY idx_ledger_deleted (deleted_at, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_bin;

CREATE TABLE category (
    id BIGINT NOT NULL AUTO_INCREMENT,
    ledger_id BIGINT NOT NULL,
    parent_category_id BIGINT NULL
        COMMENT 'NULL for top-level categories. A subcategory can move to an active top-level category in the same ledger and entry type.',
    entry_type TINYINT UNSIGNED NOT NULL COMMENT '0 = expense, 1 = income',
    name VARCHAR(12) NOT NULL,
    active_name_key VARCHAR(12)
        GENERATED ALWAYS AS (CASE WHEN deleted_at IS NULL THEN LOWER(name) END) VIRTUAL,
    deleted_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_category_ledger_active_name UNIQUE (ledger_id, active_name_key),
    CONSTRAINT chk_category_name_length CHECK (CHAR_LENGTH(name) > 0),
    CONSTRAINT chk_category_entry_type CHECK (entry_type IN (0, 1)),
    KEY idx_category_ledger_parent (ledger_id, parent_category_id, deleted_at, created_at DESC, id DESC)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_bin;

CREATE TABLE ledger_entry (
    id BIGINT NOT NULL AUTO_INCREMENT,
    ledger_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    entry_type TINYINT UNSIGNED NOT NULL COMMENT '0 = expense, 1 = income',
    amount DECIMAL(19, 2) NOT NULL,
    occurred_at_epoch_second BIGINT NOT NULL,
    remark TEXT NULL,
    deleted_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT chk_ledger_entry_type CHECK (entry_type IN (0, 1)),
    CONSTRAINT chk_ledger_entry_amount CHECK (amount > 0),
    KEY idx_ledger_entry_time (ledger_id, deleted_at, occurred_at_epoch_second DESC, id DESC),
    KEY idx_ledger_entry_type_time (ledger_id, deleted_at, entry_type, occurred_at_epoch_second DESC, id DESC),
    KEY idx_ledger_entry_category_time (ledger_id, category_id, deleted_at, occurred_at_epoch_second DESC, id DESC)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_bin;
