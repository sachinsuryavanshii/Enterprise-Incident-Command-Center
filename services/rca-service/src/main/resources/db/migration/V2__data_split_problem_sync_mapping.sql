-- Guideline 5 Data Split Migration:
-- Problems, RCA findings, corrective actions (problem_task), and incident links live in ServiceNow only.
-- MySQL stores ONLY problem_sync_mapping (problem_number <-> sn_sys_id + sync state) and audit_event.

DROP TABLE IF EXISTS problem_incident;
DROP TABLE IF EXISTS corrective_action;
DROP TABLE IF EXISTS problem;

CREATE TABLE IF NOT EXISTS problem_sync_mapping (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    problem_number VARCHAR(40)  NOT NULL,
    sn_sys_id      VARCHAR(64)  NOT NULL,
    sync_status    VARCHAR(20)  NOT NULL DEFAULT 'SYNCED',
    sync_source    VARCHAR(20)  NOT NULL DEFAULT 'icc',
    last_synced_at DATETIME(6),
    sn_updated_on  VARCHAR(32),
    sync_error     VARCHAR(500),
    created_at     DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at     DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_problem_mapping_number (problem_number),
    UNIQUE KEY uk_problem_mapping_sn_sys_id (sn_sys_id)
);

ALTER TABLE audit_event
    ADD COLUMN actor_sys_id VARCHAR(64) NULL AFTER actor_id,
    ADD COLUMN entity_ref   VARCHAR(64) NULL AFTER entity_id;
