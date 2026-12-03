# Neon PostgreSQL Backup & Restore Guide (PowerShell)
# Usage:
#   $env:NEON_PG_URI = "postgresql://<user>:<pass>@<host>/<db>?sslmode=require"
#   .\scripts\backup-postgres.ps1

param(
    [string]$OutDir = ".\data\backups\pg_dumps"
)

if (-not $env:NEON_PG_URI) {
    Write-Error "Set NEON_PG_URI environment variable first (postgresql://...?sslmode=require)."
    exit 1
}

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$ts = Get-Date -Format "yyyyMMdd_HHmmss"
$dumpFile = Join-Path $OutDir "aeroline_$ts.sql"

pg_dump $env:NEON_PG_URI --no-owner --no-acl -f $dumpFile
if ($LASTEXITCODE -eq 0) {
    Write-Host "Backup saved: $dumpFile" -ForegroundColor Green
    Write-Host "To restore: psql `"$env:NEON_PG_URI`" -f `"$dumpFile`""
} else {
    Write-Error "pg_dump failed with exit code $LASTEXITCODE"
}
