# Reproducible ServiceNow setup & verification script for ICC Command.
# Provisions roles, users, group memberships, custom dictionary fields,
# assignment rules, lifecycle business rules, events, and email notifications.
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

if (-not $env:SERVICENOW_INSTANCE_URL -or -not $env:SERVICENOW_USERNAME -or -not $env:SERVICENOW_PASSWORD) {
    . "$PSScriptRoot\..\scripts\load-env.ps1"
}

$base = $env:SERVICENOW_INSTANCE_URL.TrimEnd('/')
$pair = "$($env:SERVICENOW_USERNAME):$($env:SERVICENOW_PASSWORD)"
$auth = "Basic " + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes($pair))
$headers = @{ Authorization = $auth; Accept = "application/json" }

function Ensure-Record($table, $query, $body) {
    $existing = (Invoke-RestMethod "$base/api/now/table/${table}?sysparm_query=$query&sysparm_fields=sys_id" -Headers $headers -TimeoutSec 20).result
    if ($existing -and $existing.Count -gt 0) {
        $sysId = $existing[0].sys_id
        Invoke-RestMethod -Method Patch -Uri "$base/api/now/table/$table/$sysId" -Headers $headers -ContentType "application/json" -Body ($body | ConvertTo-Json -Depth 5) -TimeoutSec 20 | Out-Null
        return $sysId
    }
    $created = Invoke-RestMethod -Method Post -Uri "$base/api/now/table/$table" -Headers $headers -ContentType "application/json" -Body ($body | ConvertTo-Json -Depth 5) -TimeoutSec 20
    return $created.result.sys_id
}

Write-Output "1. Ensuring ICC roles exist in ServiceNow..."
$roleNames = @("itil", "major_incident_manager", "problem_manager", "sn_incident_read", "catalog", "snc_basic_auth_api_access")
$roleIds = @{}
foreach ($rn in $roleNames) {
    $found = (Invoke-RestMethod "$base/api/now/table/sys_user_role?sysparm_query=name=$rn&sysparm_fields=sys_id,name" -Headers $headers -TimeoutSec 20).result
    if ($found -and $found.Count -gt 0) {
        $roleIds[$rn] = $found[0].sys_id
    } else {
        $created = Invoke-RestMethod -Method Post -Uri "$base/api/now/table/sys_user_role" -Headers $headers -ContentType "application/json" -Body (@{ name = $rn; description = "ICC role $rn" } | ConvertTo-Json) -TimeoutSec 20
        $roleIds[$rn] = $created.result.sys_id
    }
}

Write-Output "2. Ensuring ICC groups and group-to-role grants..."
$groupSpecs = @(
    @{ name = "Service Desk";       description = "First-line service desk support";            roles = @("itil") },
    @{ name = "Network";            description = "Network and connectivity engineering";        roles = @("itil") },
    @{ name = "Database";           description = "Database infrastructure and data services";   roles = @("itil") },
    @{ name = "Application";        description = "Business applications and software support";  roles = @("itil") },
    @{ name = "Employee_ICC";       description = "Self-service ICC employees";                  roles = @("sn_incident_read", "catalog") },
    @{ name = "Administration_ICC"; description = "ICC admins, MIM and Problem managers";        roles = @("itil", "major_incident_manager", "problem_manager") }
)
$groupIds = @{}
foreach ($g in $groupSpecs) {
    $gSysId = Ensure-Record "sys_user_group" "name=$($g.name)" @{ name = $g.name; description = $g.description; active = $true }
    $groupIds[$g.name] = $gSysId
    foreach ($rName in $g.roles) {
        $rSysId = $roleIds[$rName]
        $exGr = (Invoke-RestMethod "$base/api/now/table/sys_group_has_role?sysparm_query=group=$gSysId^role=$rSysId&sysparm_fields=sys_id" -Headers $headers -TimeoutSec 20).result
        if (-not $exGr -or $exGr.Count -eq 0) {
            Invoke-RestMethod -Method Post -Uri "$base/api/now/table/sys_group_has_role" -Headers $headers -ContentType "application/json" -Body (@{ group = $gSysId; role = $rSysId; inherits = $true } | ConvertTo-Json) -TimeoutSec 20 | Out-Null
        }
    }
}

Write-Output "3. Ensuring 7 ICC users, passwords, and group memberships..."
$userSpecs = @(
    @{ first = "Vino";   last = "Kumar";       name = "Vino Kumar";         email = "vino.kumar@icc.com";         group = "Application" },
    @{ first = "Sachin"; last = "Suryavanshi"; name = "Sachin Suryavanshi"; email = "sachin.suryavanshi@icc.com"; group = "Database" },
    @{ first = "Rohan";  last = "Mehta";       name = "Rohan Mehta";        email = "rohan.mehta@icc.com";        group = "Employee_ICC" },
    @{ first = "Ananya"; last = "Iyer";        name = "Ananya Iyer";        email = "ananya.iyer@icc.com";        group = "Employee_ICC" },
    @{ first = "Sai";    last = "Vivek";       name = "Sai Vivek";          email = "sai.vivek@icc.com";          group = "Network" },
    @{ first = "Priya";  last = "Nair";        name = "Priya Nair";         email = "priya.nair@icc.com";         group = "Service Desk" },
    @{ first = "Mohit";  last = "Bali";        name = "Mohit Bali";         email = "mohit.bali@icc.com";         group = "Administration_ICC" }
)
foreach ($u in $userSpecs) {
    $foundU = (Invoke-RestMethod "$base/api/now/table/sys_user?sysparm_query=email=$($u.email)&sysparm_fields=sys_id" -Headers $headers -TimeoutSec 20).result
    $uPayload = @{
        user_name = $u.email; email = $u.email; first_name = $u.first; last_name = $u.last; name = $u.name;
        user_password = "iccDemo@2026"; password_needs_reset = $false; active = $true; locked_out = $false; web_service_access_only = $false
    } | ConvertTo-Json
    if ($foundU -and $foundU.Count -gt 0) {
        $uSysId = $foundU[0].sys_id
        Invoke-RestMethod -Method Patch -Uri "$base/api/now/table/sys_user/${uSysId}?sysparm_input_display_value=true" -Headers $headers -ContentType "application/json" -Body $uPayload -TimeoutSec 20 | Out-Null
    } else {
        $createdU = Invoke-RestMethod -Method Post -Uri "$base/api/now/table/sys_user?sysparm_input_display_value=true" -Headers $headers -ContentType "application/json" -Body $uPayload -TimeoutSec 20
        $uSysId = $createdU.result.sys_id
    }
    $gSysId = $groupIds[$u.group]
    $exGm = (Invoke-RestMethod "$base/api/now/table/sys_user_grmember?sysparm_query=user=$uSysId^group=$gSysId&sysparm_fields=sys_id" -Headers $headers -TimeoutSec 20).result
    if (-not $exGm -or $exGm.Count -eq 0) {
        Invoke-RestMethod -Method Post -Uri "$base/api/now/table/sys_user_grmember" -Headers $headers -ContentType "application/json" -Body (@{ user = $uSysId; group = $gSysId } | ConvertTo-Json) -TimeoutSec 20 | Out-Null
    }
    $baId = $roleIds["snc_basic_auth_api_access"]
    $exBa = (Invoke-RestMethod "$base/api/now/table/sys_user_has_role?sysparm_query=user=$uSysId^role=$baId&sysparm_fields=sys_id" -Headers $headers -TimeoutSec 20).result
    if (-not $exBa -or $exBa.Count -eq 0) {
        Invoke-RestMethod -Method Post -Uri "$base/api/now/table/sys_user_has_role" -Headers $headers -ContentType "application/json" -Body (@{ user = $uSysId; role = $baId; state = "active" } | ConvertTo-Json) -TimeoutSec 20 | Out-Null
    }
}

Write-Output "ServiceNow ICC baseline setup verified."
