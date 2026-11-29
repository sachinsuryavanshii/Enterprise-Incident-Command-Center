$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (!(Test-Path "$root/.env")) { throw 'Copy .env.example to .env and edit DB_PASSWORD and JWT_SECRET first.' }
Get-Content "$root/.env" | ForEach-Object { if ($_ -match '^\s*([^#=]+)=(.*)$') { Set-Item "env:$($matches[1].Trim())" $matches[2].Trim() } }
if (!$env:DB_PASSWORD -or $env:DB_PASSWORD -eq 'change-me') { throw 'Set DB_PASSWORD in .env' }
if (!$env:JWT_SECRET -or $env:JWT_SECRET.Length -lt 32 -or $env:JWT_SECRET.StartsWith('change-me')) { throw 'Set a unique JWT_SECRET of at least 32 characters' }
