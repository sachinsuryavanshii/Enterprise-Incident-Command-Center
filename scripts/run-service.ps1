param([Parameter(Mandatory=$true)][ValidateSet('eureka-server','api-gateway','assignment-service','incident-service','major-incident-service','rca-service','dashboard-service')][string]$Service,[switch]$Demo)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/load-env.ps1"
Set-Location (Split-Path -Parent $PSScriptRoot)
$module = if ($Service -in @('eureka-server','api-gateway')) { "infra/$Service" } else { "services/$Service" }
$argsList = @('-pl',$module,'spring-boot:run')
if ($Demo) { $argsList += '-Dspring-boot.run.profiles=demo' }
& mvn @argsList
exit $LASTEXITCODE
