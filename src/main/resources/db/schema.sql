-- mock3 schema for a fresh MySQL database.
-- Safe to re-run: tables are created only when missing.

CREATE TABLE IF NOT EXISTS mock_module (
    id              BIGINT       NOT NULL,
    name            VARCHAR(128) NOT NULL,
    service_name    VARCHAR(128)          DEFAULT NULL,
    publish_service INT          NOT NULL DEFAULT 0,
    url_prefix      VARCHAR(64)  NOT NULL,
    enabled         INT          NOT NULL DEFAULT 1,
    description     VARCHAR(512)          DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mock_module_url_prefix (url_prefix)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mock_url (
    id            BIGINT       NOT NULL,
    module_id     BIGINT       NOT NULL,
    url           VARCHAR(512) NOT NULL,
    name          VARCHAR(128) NOT NULL,
    description   VARCHAR(512)          DEFAULT NULL,
    logic         BIGINT                DEFAULT NULL,
    response_type INT          NOT NULL DEFAULT 1,
    enabled       INT          NOT NULL DEFAULT 1,
    remark        VARCHAR(512)          DEFAULT NULL,
    create_by     BIGINT                DEFAULT NULL,
    create_time   DATETIME              DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mock_url_module_path (module_id, url),
    KEY idx_mock_url_module (module_id),
    KEY idx_mock_url_logic (logic)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mock_url_logic (
    id          BIGINT       NOT NULL,
    create_by   BIGINT                DEFAULT NULL,
    create_time DATETIME              DEFAULT NULL,
    sub_url     VARCHAR(512) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mock_response (
    id          BIGINT       NOT NULL,
    name        VARCHAR(128) NOT NULL,
    url_id      BIGINT       NOT NULL,
    content     MEDIUMTEXT,
    http_status INT          NOT NULL DEFAULT 200,
    enable      INT          NOT NULL DEFAULT 1,
    description VARCHAR(512)          DEFAULT NULL,
    method      VARCHAR(16)  NOT NULL,
    priority    INT          NOT NULL DEFAULT 0,
    fallback    INT          NOT NULL DEFAULT 0,
    match_rules TEXT,
    remark      VARCHAR(512)          DEFAULT NULL,
    create_by   BIGINT                DEFAULT NULL,
    create_time DATETIME              DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_mock_response_url (url_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mock_response_header (
    id               BIGINT       NOT NULL,
    name             VARCHAR(128) NOT NULL,
    value            VARCHAR(1024)         DEFAULT NULL,
    mock_response_id BIGINT       NOT NULL,
    remark           VARCHAR(512)          DEFAULT NULL,
    create_by        BIGINT                DEFAULT NULL,
    create_time      DATETIME              DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_mock_response_header_resp (mock_response_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mock_response_restful (
    response_id   BIGINT       NOT NULL,
    create_by     BIGINT                DEFAULT NULL,
    create_time   DATETIME              DEFAULT NULL,
    url_id        BIGINT                DEFAULT NULL,
    content       MEDIUMTEXT,
    status_code   INT                   DEFAULT NULL,
    description   VARCHAR(512)          DEFAULT NULL,
    custom_header VARCHAR(2048)         DEFAULT NULL,
    http_method   INT                   DEFAULT NULL,
    remark        VARCHAR(512)          DEFAULT NULL,
    PRIMARY KEY (response_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mock_log (
    id              BIGINT        NOT NULL,
    request_url     VARCHAR(1024)          DEFAULT NULL,
    request_ip      VARCHAR(64)            DEFAULT NULL,
    request_method  VARCHAR(16)            DEFAULT NULL,
    hit_url         VARCHAR(512)           DEFAULT NULL,
    matched_rule    VARCHAR(128)           DEFAULT NULL,
    duration_ms     INT                    DEFAULT NULL,
    response_status INT                    DEFAULT NULL,
    response_header TEXT,
    response_body   MEDIUMTEXT,
    remark          VARCHAR(512)           DEFAULT NULL,
    create_by       BIGINT                 DEFAULT NULL,
    create_time     DATETIME               DEFAULT NULL,
    PRIMARY KEY (id),
    KEY idx_mock_log_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mock_user (
    id            BIGINT       NOT NULL,
    username      VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(128) NOT NULL,
    display_name  VARCHAR(128)          DEFAULT NULL,
    role          VARCHAR(16)  NOT NULL,
    enabled       INT          NOT NULL DEFAULT 1,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mock_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mock_project_member (
    id         BIGINT      NOT NULL,
    module_id  BIGINT      NOT NULL,
    user_id    BIGINT      NOT NULL,
    permission VARCHAR(16) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mock_project_member (module_id, user_id),
    KEY idx_mock_project_member_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
