package com.icc.common.jwt;

/**
 * Role and governance group constants synchronized from ServiceNow sys_user_role / sys_user_group.
 */
public final class Roles {

    public static final String ITIL = "itil";
    public static final String MAJOR_INCIDENT_MANAGER = "major_incident_manager";
    public static final String PROBLEM_MANAGER = "problem_manager";
    public static final String SN_INCIDENT_READ = "sn_incident_read";
    public static final String CATALOG = "catalog";

    public static final String GROUP_ADMINISTRATION_ICC = "Administration_ICC";
    public static final String GROUP_EMPLOYEE_ICC = "Employee_ICC";

    private Roles() {
    }
}
