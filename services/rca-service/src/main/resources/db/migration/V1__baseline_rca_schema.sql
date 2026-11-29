-- Baseline schema for icc_rca (version 1).
CREATE TABLE IF NOT EXISTS problem (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    number              VARCHAR(20)  NOT NULL,
    title               VARCHAR(200) NOT NULL,
    description         TEXT         NOT NULL,
    status              VARCHAR(20)  NOT NULL,
    root_cause          TEXT,
    root_cause_category VARCHAR(60),
    workaround          TEXT,
    major_incident_id   BIGINT,
    created_by_id       BIGINT       NOT NULL,
    created_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    closed_at           DATETIME(6),
    external_id         VARCHAR(64),
    external_number     VARCHAR(40),
    sync_status         VARCHAR(20)  NOT NULL DEFAULT 'LOCAL_ONLY',
    last_synced_at      DATETIME(6),
    correlation_id      VARCHAR(64),
    PRIMARY KEY (id),
    UNIQUE KEY uk_problem_number (number)
);

CREATE TABLE IF NOT EXISTS corrective_action (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    problem_id  BIGINT      NOT NULL,
    description TEXT        NOT NULL,
    owner_id    BIGINT      NOT NULL,
    due_date    DATE        NOT NULL,
    status      VARCHAR(10) NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS problem_incident (
    problem_id  BIGINT NOT NULL,
    incident_id BIGINT NOT NULL,
    PRIMARY KEY (problem_id, incident_id)
);

CREATE TABLE IF NOT EXISTS audit_event (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    actor_id       BIGINT,
    action         VARCHAR(60)  NOT NULL,
    entity_type    VARCHAR(40)  NOT NULL,
    entity_id      BIGINT,
    details        VARCHAR(500),
    correlation_id VARCHAR(64),
    created_at     DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_audit_created (created_at)
);
