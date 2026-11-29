# ServiceNow Setup & Update Set Guide (ICC Command)

This guide documents all configuration, identities, schema extensions, assignment rules, SLAs, events, notifications, and workflow Business Rules configured directly inside ServiceNow (`https://dev483826.service-now.com`) so that ServiceNow is the single authoritative system of record for users, groups, roles, incidents, major incidents, problems, RCAs, and workflows.

You can reproduce or verify the full ServiceNow configuration automatically with:

```powershell
Set-ExecutionPolicy -Scope Process Bypass -Force
. .\scripts\load-env.ps1
.\servicenow\setup-servicenow.ps1
```

---

## 1. Groups & Roles (`sys_user_group`, `sys_user_role`, `sys_group_has_role`)

| Group Name | Role(s) Assigned via `sys_group_has_role` | Purpose |
|---|---|---|
| `Application` | `itil` | Application & software support group |
| `Database` | `itil` | Database infrastructure group |
| `Network` | `itil` | Network & connectivity engineering group |
| `Service Desk` | `itil` | First-line Service Desk group |
| `Employee_ICC` | `sn_incident_read`, `catalog` | Self-service employee portal group (minimum 1 role rule enforced) |
| `Administration_ICC` | `itil`, `major_incident_manager`, `problem_manager` | ICC executive/command administrators, MIM & Problem managers |

> **Guideline 7 Compliance**: Every group has at least 1 role in `sys_group_has_role`, and every user belongs to at least 1 group in `sys_user_grmember`. Spring Boot's `assignment-service` verifies this compliance on startup, at every login, and via `/actuator/health` (`rbacCompliance`).

---

## 2. Users & Memberships (`sys_user`, `sys_user_grmember`, `sys_user_has_role`)

All 7 ICC users are created/managed in ServiceNow `sys_user` with `user_name = email`, `active = true`, `locked_out = false`, `web_service_access_only = false`, password `iccDemo@2026` (stored hashed by ServiceNow via `?sysparm_input_display_value=true`), and `snc_basic_auth_api_access` so Spring Boot validates credentials directly against ServiceNow REST Table API at login.

| Group | Full Name | Email (`user_name`) | Effective ICC Roles | ServiceNow `sys_id` |
|---|---|---|---|---|
| `Application` | Vino Kumar | `vino.kumar@icc.com` | `itil` | `5ceac64e83745f10f6f75529feaad345` |
| `Database` | Sachin Suryavanshi | `sachin.suryavanshi@icc.com` | `itil` | `08eac64e83745f10f6f75529feaad320` |
| `Employee_ICC` | Rohan Mehta | `rohan.mehta@icc.com` | `sn_incident_read`, `catalog` | `e8eac64e83745f10f6f75529feaad35e` |
| `Employee_ICC` | Ananya Iyer | `ananya.iyer@icc.com` | `sn_incident_read`, `catalog` | `b0eac64e83745f10f6f75529feaad36b` |
| `Network` | Sai Vivek | `sai.vivek@icc.com` | `itil` | `77da864e83745f10f6f75529feaad3e2` |
| `Service Desk` | Priya Nair | `priya.nair@icc.com` | `itil` | `23da864e83745f10f6f75529feaad3bd` |
| `Administration_ICC` | Mohit Bali | `mohit.bali@icc.com` | `itil`, `major_incident_manager`, `problem_manager` | `87da864e83745f10f6f75529feaad396` |

---

## 3. Custom Schema Extensions (`sys_dictionary`, `sys_choice`)

Added via `sys_dictionary` on `incident` and `problem` so all Major Incident & RCA data stays in ServiceNow rather than duplicate MySQL tables:

| Table | Column (`element`) | Type | Purpose |
|---|---|---|---|
| `incident` | `u_major_incident_state` | String (`PROPOSED`, `DECLARED`, `MITIGATING`, `RESOLVED`, `CLOSED`) | Authoritative Major Incident lifecycle stage |
| `incident` | `u_major_incident_number` | String (40) | Sequential Major Incident number (`MI-0001`, etc., generated on approval via `icc.major_incident.seq`) |
| `incident` | `u_major_proposed_by` | Reference (`sys_user`) | Engineer (`itil`) who proposed the Major Incident |
| `incident` | `u_major_proposed_at` | Date/Time | Timestamp of Major Incident proposal |
| `incident` | `u_major_proposal_reason` | String (1000) | Business impact / justification submitted at proposal |
| `incident` | `u_major_rejection_reason` | String (1000) | Reviewer rejection comment when proposal is declined |
| `incident` | `u_major_reviewed_by` | Reference (`sys_user`) | `major_incident_manager` who approved or rejected the proposal |
| `incident` | `u_major_reviewed_at` | Date/Time | Timestamp of Major Incident proposal review |
| `incident` | `u_major_commander` | Reference (`sys_user`) | Major Incident commander |
| `incident` | `u_major_declared_by` | Reference (`sys_user`) | Administrator who declared the Major Incident |
| `incident` | `u_major_declared_at` | Date/Time | Timestamp of Major Incident declaration |
| `incident` | `u_major_impact_summary` | String (1000) | Business impact summary |
| `incident` | `u_problem` | Reference (`problem`) | Links incident(s) to an authoritative ServiceNow `problem` |
| `problem` | `u_root_cause_category` | String (120) | ICC root cause classification alongside native `cause_notes` / `fix_notes` / `workaround` |

---

## 4. Workflows, Routing & Data Lookups in ServiceNow

1. **Priority Matrix (`dl_u_priority`)**:
   - ServiceNow Priority Data Lookup calculates `priority` natively from `impact` and `urgency` on insert/update. Zero priority calculation exists in Spring Boot or React.
2. **Category Auto-Routing (`sysrule_assignment`)**:
   - `ICC Auto-Route: Network` (Order `100`): `category=network^assignment_groupISEMPTY^EQ` -> `Network`
   - `ICC Auto-Route: Database` (Order `110`): `category=database^assignment_groupISEMPTY^EQ` -> `Database`
   - `ICC Auto-Route: Application` (Order `120`): `categoryINsoftware,internal_applications^assignment_groupISEMPTY^EQ` -> `Application`
   - `ICC Auto-Route: Service Desk` (Order `130`): `categoryINhardware,access,inquiry,password_reset,other^ORcategoryISEMPTY^assignment_groupISEMPTY^EQ` -> `Service Desk`
3. **Incident Lifecycle Business Rule (`sys_script` - Before Insert/Update, Order `50`)**:
   - **Name**: `ICC Incident Lifecycle Guard`
   - Enforces the full incident state flow (`New -> In Progress -> Resolved -> Reopen (In Progress) / Close -> Closed`):
     - Blocks all state changes and reopens from `Closed (7)` or `Canceled (8)`.
     - Enforces `Close (7)` is allowed only from `Resolved (6)`.
     - Enforces `Resolved (6)` can only transition to `In Progress (2)` (Reopen) or `Closed (7)` (Close), and requires a mandatory comment/reason (`comments` or `work_notes`) to reopen (stored in `sys_journal_field` Activity log).
     - Requires `close_notes` before `Resolved (6)`, sets `resolved_at` / `closed_at`, defaults `assigned_to` when moved to `In Progress (2)`, clears `assigned_to` on group reassignment, and pairs with ServiceNow's SLA pause/resume rules (`incident_state=6` pauses Resolution SLAs; reopening to `2` resumes them automatically).
4. **Major Incident Workflow Business Rule (`sys_script` - Before Insert/Update, Order `60`)**:
   - **Name**: `ICC Major Incident Workflow`
   - Enforces the full proposal & declaration flow:
     - **Propose (`'' -> PROPOSED`)**: allowed only from Incident `state = 2` (In Progress) with mandatory `u_major_proposal_reason`; stamps `u_major_proposed_by` & `u_major_proposed_at`.
     - **Approve (`PROPOSED -> DECLARED`)**: blocks self-approval (`u_major_proposed_by === reviewer`), generates sequential `u_major_incident_number` (`MI-0001`, ...) from `sys_properties` `icc.major_incident.seq`, populates `u_major_declared_by` / `u_major_declared_at` / `u_major_reviewed_by` / `u_major_reviewed_at` / `u_major_commander`, and allows approving any proposed `In Progress` incident regardless of priority.
     - **Reject (`PROPOSED -> ''`)**: requires mandatory `u_major_rejection_reason`, returns the incident cleanly to `In Progress (2)` as a normal incident, and records `u_major_reviewed_by` / `u_major_reviewed_at`.
     - **Direct Declare (`'' -> DECLARED`)**: requires Priority `1`.
     - Enforces strict post-declaration progression `DECLARED -> MITIGATING -> RESOLVED -> CLOSED`, auto-syncs underlying incident `state` to `Resolved (6)` / `Closed (7)` and timestamps, and appends `[MI-PROPOSAL]` / `[MI-TIMELINE]` audit entries to `work_notes` (`sys_journal_field`).
5. **Problem & RCA Workflow (`ProblemModel` + `ICC Problem and RCA Workflow Guard` + `ICC Problem Workflow` Scripted REST API)**:
   - Uses ServiceNow native `ProblemModel` state progression (`101 New -> 102 Assess -> 103 Root Cause Analysis -> 104 Fix in Progress -> 106 Resolved -> 107 Closed`) and `problem_task` (`PTASK`) corrective actions (`151 New -> 152 Assess -> 154 Work in Progress -> 157 Closed`).
   - Root Cause Category choices (`Configuration`, `Hardware Failure`, `Software Bug`, `Capacity`, `Network`, `Human Error`, `Third-Party`) are stored in ServiceNow `sys_choice` on `problem.u_root_cause_category`.
   - `ICC Problem and RCA Workflow Guard` (`when=before`, `order=50` on `problem`) enforces strict forward transitions (`101 -> 102 -> 103 -> 104 -> 106 -> 107`), requires non-empty `cause_notes` before moving to `Fix in Progress (104)` / `Resolved (106)` / `Closed (107)`, requires all child `problem_task` records to have `state = 157 (Closed)` before moving to `Resolved (106)` or `Closed (107)`, and makes `Closed (107)` final.
   - `ICC Problem Workflow` Scripted REST API (`sys_ws_definition`, base URI `/api/2316129/icc_problem`, operations `/problems/{sysId}/transition` and `/tasks/{sysId}/transition`) runs `GlideRecord.update()` natively inside ServiceNow so read-only `problem.state` / `problem_task.state` overrides and Data Policies integrate cleanly while triggering all Business Rules and returning exact workflow errors (`HTTP 409`).
6. **SLA (`contract_sla` -> `task_sla`)**:
   - ServiceNow SLA engine attaches and tracks Response & Resolution SLAs automatically on incidents (`P1` 15m/1h, `P2` 1h/8h, etc.); Spring Boot reads live `task_sla` metrics via Table API.
7. **Events, Notifications & Webhook Sync (`sysevent_register`, `sysevent_email_action`, `sys_script`)**:
   - Registered events: `icc.incident.updated`, `icc.major_incident.proposed`, `icc.major_incident.rejected`, `icc.major_incident.updated`, `icc.problem.updated` with active email notifications in `sysevent_email_action` (including notifying `Administration_ICC` / `major_incident_manager` on proposals and `u_major_proposed_by` on rejections).
   - Async Business Rules `ICC Outbound Sync Event and Webhook` (`incident` — pushes `sys_id`, `number`, `category`, `subcategory`, `u_major_incident_state`, `sys_updated_on`) and `ICC Problem Outbound Event and Webhook` (`problem`) queue events and optionally invoke `sn_ws.RESTMessageV2` against `sys_properties` (`icc.webhook.url`, `icc.problem.webhook.url`) alongside Spring Boot's `sys_updated_on` polling fallback.
8. **Dependent Incident Subcategories (`sys_choice`, `sys_dictionary`)**:
   - `incident.subcategory` uses `dependent_on_field=category` (`use_dependent_field=true`); valid choices are queried live from ServiceNow `sys_choice` (`name=incident^element=subcategory^dependent_value={category}^inactive=false^language=en`) and mandatory requirement is checked live from `sys_dictionary`.
