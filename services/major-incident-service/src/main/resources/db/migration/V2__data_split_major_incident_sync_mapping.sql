-- Guideline 5 Data Split Migration:
-- Major Incidents and timelines are stored and governed in ServiceNow only (incident.u_major_* + sys_journal_field).
-- MySQL retains ONLY sync mappings and application audit logs.

DROP TABLE IF EXISTS timeline_entry;
DROP TABLE IF EXISTS major_incident;

CREATE TABLE IF NOT EXISTS major_incident_sync_mapping (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    incident_number VARCHAR(40)  NOT NULL,
    sn_sys_id       VARCHAR(64)  NOT NULL,
    sync_status     VARCHAR(20)  NOT NULL DEFAULT 'SYNCED',
    sync_source     VARCHAR(20)  NOT NULL DEFAULT 'icc',
    last_synced_at  DATETIME(6),
    sn_updated_on   VARCHAR(32),
    sync_error      VARCHAR(500),
    created_at      DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at      DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_mi_mapping_number (incident_number),
    UNIQUE KEY uk_mi_mapping_sn_sys_id (sn_sys_id)
);

ALTER TABLE audit_event
    ADD COLUMN actor_sys_id VARCHAR(64) NULL AFTER actor_id,
    ADD COLUMN entity_ref   VARCHAR(64) NULL AFTER entity_id;
