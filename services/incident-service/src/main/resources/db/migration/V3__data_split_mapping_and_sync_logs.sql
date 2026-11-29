-- Guideline 5 Data Split Migration:
-- Remove duplicated ServiceNow domain tables (incident, incident_comment).
-- Store ONLY application-specific metadata in MySQL:
--   1. incident_sync_mapping (incident_number <-> sn_sys_id + sync state)
--   2. sync_error_log (outbound retry queue & error logs)
--   3. sync_cursor (sys_updated_on polling watermark)
--   4. audit_event (application audit trail referencing sn_sys_id / incident_number)

CREATE TABLE IF NOT EXISTS incident_sync_mapping (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    incident_number  VARCHAR(40)  NOT NULL,
    sn_sys_id        VARCHAR(64)  NOT NULL,
    sync_status      VARCHAR(20)  NOT NULL DEFAULT 'SYNCED',
    sync_source      VARCHAR(20)  NOT NULL DEFAULT 'icc',
    last_synced_at   DATETIME(6),
    sn_updated_on    VARCHAR(32),
    sync_error       VARCHAR(500),
    sync_retry_count INT          NOT NULL DEFAULT 0,
    correlation_id   VARCHAR(64),
    created_at       DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at       DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_mapping_number (incident_number),
    UNIQUE KEY uk_mapping_sn_sys_id (sn_sys_id),
    KEY idx_mapping_sync_status (sync_status)
);

INSERT IGNORE INTO incident_sync_mapping (
    incident_number, sn_sys_id, sync_status, sync_source,
    last_synced_at, sn_updated_on, sync_error, sync_retry_count,
    correlation_id, created_at, updated_at
)
SELECT number, sn_sys_id, sync_status, sync_source,
       last_synced_at, sn_updated_on, sync_error, sync_retry_count,
       correlation_id, created_at, updated_at
FROM incident
WHERE sn_sys_id IS NOT NULL AND sn_sys_id <> '';

CREATE TABLE IF NOT EXISTS sync_error_log (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    entity_type     VARCHAR(30)   NOT NULL,
    incident_number VARCHAR(40),
    sn_sys_id       VARCHAR(64),
    operation       VARCHAR(30)   NOT NULL,
    payload_json    TEXT,
    error_message   VARCHAR(1000) NOT NULL,
    retry_count     INT           NOT NULL DEFAULT 0,
    resolved        BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at      DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    last_attempt_at DATETIME(6),
    PRIMARY KEY (id),
    KEY idx_sync_error_open (resolved, retry_count)
);

ALTER TABLE audit_event
    ADD COLUMN actor_sys_id VARCHAR(64) NULL AFTER actor_id,
    ADD COLUMN entity_ref   VARCHAR(64) NULL AFTER entity_id;

DROP TABLE IF EXISTS incident_comment;
DROP TABLE IF EXISTS incident;
