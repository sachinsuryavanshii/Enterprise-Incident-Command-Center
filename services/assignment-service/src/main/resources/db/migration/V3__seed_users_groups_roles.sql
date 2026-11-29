-- Seed exact ICC groups, roles, users (password: iccDemo@2026), and category assignment rules.
-- Also stores real ServiceNow sys_ids for groups and users.

INSERT INTO `groups` (id, name, description, sn_group_sys_id, support_group) VALUES
    (1, 'Service Desk',       'First line service desk support',                         'd625dccec0a8016700a222a0f7900d06', TRUE),
    (2, 'Network',            'Network and connectivity engineering',                    '287ebd7da9fe198100f92cc8d1d2154e', TRUE),
    (3, 'Database',           'Database infrastructure and data services',               '287ee6fea9fe198100ada7950d0b1b73', TRUE),
    (4, 'Application',        'Business applications and software engineering',          'd6da864e83745f10f6f75529feaad32d', TRUE),
    (5, 'Employee_ICC',       'Self-service employees (read own incidents + catalog)',   '22da864e83745f10f6f75529feaad34b', FALSE),
    (6, 'Administration_ICC', 'Command center administrators, MIM & Problem Managers',   'fada864e83745f10f6f75529feaad357', TRUE)
ON DUPLICATE KEY UPDATE
    name = VALUES(name),
    description = VALUES(description),
    sn_group_sys_id = VALUES(sn_group_sys_id),
    support_group = VALUES(support_group);

INSERT INTO roles (id, name, description) VALUES
    (1, 'itil',                   'ITIL engineer: work incidents, update state, add work notes, resolve'),
    (2, 'major_incident_manager', 'Declare and manage Major Incidents'),
    (3, 'problem_manager',        'Manage Problems, Root Cause Analysis, and Corrective Actions'),
    (4, 'sn_incident_read',       'Read-only access to own reported incidents'),
    (5, 'catalog',                'Create incidents and submit service catalog requests')
ON DUPLICATE KEY UPDATE
    name = VALUES(name),
    description = VALUES(description);

-- BCrypt hash of: iccDemo@2026
INSERT INTO users (id, username, email, password_hash, full_name, sn_user_sys_id, active) VALUES
    (1, 'mohit.bali@icc.com',         'mohit.bali@icc.com',         '$2a$10$t18IUnEXGKTXsf1xA7A3hOfI2sHF.rMXz4eelMPlgWaJYrYO/coVO', 'Mohit Bali',         '87da864e83745f10f6f75529feaad396', TRUE),
    (2, 'priya.nair@icc.com',         'priya.nair@icc.com',         '$2a$10$t18IUnEXGKTXsf1xA7A3hOfI2sHF.rMXz4eelMPlgWaJYrYO/coVO', 'Priya Nair',         '23da864e83745f10f6f75529feaad3bd', TRUE),
    (3, 'sai.vivek@icc.com',          'sai.vivek@icc.com',          '$2a$10$t18IUnEXGKTXsf1xA7A3hOfI2sHF.rMXz4eelMPlgWaJYrYO/coVO', 'Sai Vivek',          '77da864e83745f10f6f75529feaad3e2', TRUE),
    (4, 'sachin.suryavanshi@icc.com', 'sachin.suryavanshi@icc.com', '$2a$10$t18IUnEXGKTXsf1xA7A3hOfI2sHF.rMXz4eelMPlgWaJYrYO/coVO', 'Sachin Suryavanshi', '08eac64e83745f10f6f75529feaad320', TRUE),
    (5, 'vino.kumar@icc.com',         'vino.kumar@icc.com',         '$2a$10$t18IUnEXGKTXsf1xA7A3hOfI2sHF.rMXz4eelMPlgWaJYrYO/coVO', 'Vino Kumar',         '5ceac64e83745f10f6f75529feaad345', TRUE),
    (6, 'rohan.mehta@icc.com',        'rohan.mehta@icc.com',        '$2a$10$t18IUnEXGKTXsf1xA7A3hOfI2sHF.rMXz4eelMPlgWaJYrYO/coVO', 'Rohan Mehta',        'e8eac64e83745f10f6f75529feaad35e', TRUE),
    (7, 'ananya.iyer@icc.com',        'ananya.iyer@icc.com',        '$2a$10$t18IUnEXGKTXsf1xA7A3hOfI2sHF.rMXz4eelMPlgWaJYrYO/coVO', 'Ananya Iyer',        'b0eac64e83745f10f6f75529feaad36b', TRUE)
ON DUPLICATE KEY UPDATE
    username = VALUES(username),
    email = VALUES(email),
    password_hash = VALUES(password_hash),
    full_name = VALUES(full_name),
    sn_user_sys_id = VALUES(sn_user_sys_id),
    active = VALUES(active);

INSERT IGNORE INTO user_groups (user_id, group_id) VALUES
    (1, 6), -- Mohit Bali -> Administration_ICC
    (2, 1), -- Priya Nair -> Service Desk
    (3, 2), -- Sai Vivek -> Network
    (4, 3), -- Sachin Suryavanshi -> Database
    (5, 4), -- Vino Kumar -> Application
    (6, 5), -- Rohan Mehta -> Employee_ICC
    (7, 5); -- Ananya Iyer -> Employee_ICC

INSERT IGNORE INTO user_roles (user_id, role_id) VALUES
    (1, 1), (1, 2), (1, 3), -- Mohit Bali -> itil, major_incident_manager, problem_manager
    (2, 1),                 -- Priya Nair -> itil
    (3, 1),                 -- Sai Vivek -> itil
    (4, 1),                 -- Sachin Suryavanshi -> itil
    (5, 1),                 -- Vino Kumar -> itil
    (6, 4), (6, 5),         -- Rohan Mehta -> sn_incident_read, catalog
    (7, 4), (7, 5);         -- Ananya Iyer -> sn_incident_read, catalog

INSERT INTO assignment_rule (id, category, team_id, active) VALUES
    (1, 'Hardware', 1, TRUE),
    (2, 'Software', 4, TRUE),
    (3, 'Network',  2, TRUE),
    (4, 'Database', 3, TRUE),
    (5, 'Access',   1, TRUE),
    (6, 'Other',    1, TRUE)
ON DUPLICATE KEY UPDATE
    team_id = VALUES(team_id),
    active = VALUES(active);

SET @fk_group_exists := (
    SELECT COUNT(*)
    FROM information_schema.TABLE_CONSTRAINTS
    WHERE CONSTRAINT_SCHEMA = DATABASE()
      AND TABLE_NAME = 'assignment_rule'
      AND CONSTRAINT_NAME = 'fk_assignment_rule_group'
      AND CONSTRAINT_TYPE = 'FOREIGN KEY'
);
SET @add_fk_sql := IF(@fk_group_exists = 0,
    'ALTER TABLE assignment_rule ADD CONSTRAINT fk_assignment_rule_group FOREIGN KEY (team_id) REFERENCES `groups` (id)',
    'SELECT 1');
PREPARE stmt_add_fk FROM @add_fk_sql;
EXECUTE stmt_add_fk;
DEALLOCATE PREPARE stmt_add_fk;
