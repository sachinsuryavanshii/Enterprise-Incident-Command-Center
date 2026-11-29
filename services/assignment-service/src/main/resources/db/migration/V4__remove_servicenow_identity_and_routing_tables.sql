-- Guideline 5 & 6 Data Split:
-- Remove duplicated ServiceNow identity tables (users, groups, roles, user_groups, user_roles)
-- and ServiceNow routing workflow table (assignment_rule).
-- Retain only application-specific tables: audit_event, user_preference, app_setting.

DROP TABLE IF EXISTS assignment_rule;
DROP TABLE IF EXISTS user_roles;
DROP TABLE IF EXISTS user_groups;
DROP TABLE IF EXISTS users;
DROP TABLE IF EXISTS `groups`;
DROP TABLE IF EXISTS roles;

ALTER TABLE audit_event
    ADD COLUMN actor_sys_id VARCHAR(64) NULL AFTER actor_id,
    ADD COLUMN entity_ref   VARCHAR(64) NULL AFTER entity_id;

CREATE TABLE IF NOT EXISTS user_preference (
    user_sys_id              VARCHAR(64) NOT NULL,
    default_dashboard        VARCHAR(64) NULL,
    refresh_interval_seconds INT         NOT NULL DEFAULT 10,
    compact_mode             BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_at               DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_sys_id)
);

CREATE TABLE IF NOT EXISTS app_setting (
    setting_key   VARCHAR(100)  NOT NULL,
    setting_value VARCHAR(1000) NOT NULL,
    updated_at    DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (setting_key)
);

INSERT INTO app_setting (setting_key, setting_value)
VALUES ('identity.source', 'SERVICENOW'), ('workflow.source', 'SERVICENOW')
ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value);
