-- GhostDeck v1 schema

CREATE TABLE IF NOT EXISTS users (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    email        VARCHAR(255) UNIQUE NOT NULL,
    password     VARCHAR(255) NOT NULL,
    name         VARCHAR(50)  NOT NULL,
    created_at   TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS devices (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id      BIGINT       NOT NULL,
    device_name  VARCHAR(100) NOT NULL,
    os_info      VARCHAR(100),
    device_token VARCHAR(255) UNIQUE NOT NULL,
    last_seen    TIMESTAMP,
    created_at   TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_user_id (user_id)
);

CREATE TABLE IF NOT EXISTS session_logs (
    id                BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id           BIGINT NOT NULL,
    device_id         BIGINT NOT NULL,
    session_type      ENUM('RELAY','P2P','TURN') DEFAULT 'RELAY',
    started_at        TIMESTAMP NOT NULL,
    ended_at          TIMESTAMP,
    duration_sec      INT,
    bytes_transferred BIGINT DEFAULT 0,
    FOREIGN KEY (user_id)   REFERENCES users(id),
    FOREIGN KEY (device_id) REFERENCES devices(id),
    INDEX idx_user_date (user_id, started_at)
);
