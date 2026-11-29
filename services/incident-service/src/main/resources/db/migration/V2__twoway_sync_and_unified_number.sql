-- Unified incident numbering, ServiceNow sys_id mapping, loop prevention,
-- two-way comment deduplication, retry tracking, and polling cursor.

ALTER TABLE incident
    MODIFY COLUMN number VARCHAR(40) NOT NULL,
    MODIFY COLUMN assigned_team_id BIGINT NULL,
    ADD COLUMN sn_sys_id VARCHAR(64) NULL AFTER closed_at,
    ADD COLUMN sync_source VARCHAR(20) NOT NULL DEFAULT 'icc' AFTER sync_status,
    ADD COLUMN sn_updated_on VARCHAR(32) NULL AFTER last_synced_at,
    ADD COLUMN sync_error VARCHAR(500) NULL AFTER sn_updated_on,
    ADD COLUMN sync_retry_count INT NOT NULL DEFAULT 0 AFTER sync_error;

UPDATE incident
SET sn_sys_id = external_id
WHERE external_id IS NOT NULL AND external_id <> '';

CREATE TEMPORARY TABLE tmp_existing_incident_numbers AS
SELECT number FROM incident;

UPDATE incident i
LEFT JOIN tmp_existing_incident_numbers existing ON existing.number = i.external_number
SET i.number = i.external_number
WHERE i.external_number IS NOT NULL
  AND i.external_number <> ''
  AND existing.number IS NULL;

DROP TEMPORARY TABLE tmp_existing_incident_numbers;

ALTER TABLE incident
    ADD UNIQUE KEY uk_incident_sn_sys_id (sn_sys_id),
    DROP COLUMN external_id,
    DROP COLUMN external_number;

ALTER TABLE incident_comment
    MODIFY COLUMN author_id BIGINT NULL,
    ADD COLUMN author_name VARCHAR(120) NULL AFTER author_id,
    ADD COLUMN source VARCHAR(20) NOT NULL DEFAULT 'icc' AFTER author_name,
    ADD COLUMN sn_comment_sys_id VARCHAR(64) NULL AFTER source,
    ADD COLUMN sync_error VARCHAR(500) NULL AFTER sync_status,
    ADD UNIQUE KEY uk_comment_sn_sys_id (sn_comment_sys_id);

CREATE TABLE IF NOT EXISTS sync_cursor (
    cursor_key   VARCHAR(64) NOT NULL,
    cursor_value VARCHAR(64) NOT NULL,
    updated_at   DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (cursor_key)
);
