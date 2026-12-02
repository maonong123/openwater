param(
    [string]$EnvFile = (Join-Path $PSScriptRoot '../.env'),
    [string]$ProjectName = 'openwater',
    [string]$Output,
    [string]$Restore,
    [switch]$ConfirmRestore,
    [switch]$Help
)
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$EnvFile = [IO.Path]::GetFullPath($EnvFile)
if ($Help) {
    Write-Host 'Usage: scripts/backup.ps1 -Output FILE'
    Write-Host '       scripts/backup.ps1 -Restore FILE -ConfirmRestore'
    exit 0
}
if (-not (Test-Path -LiteralPath $EnvFile -PathType Leaf)) { throw "Backup operation failed: configuration file not found: $EnvFile" }
if ([string]::IsNullOrWhiteSpace($Output) -and [string]::IsNullOrWhiteSpace($Restore)) { throw 'Backup operation failed: specify -Output FILE or -Restore FILE' }
if ($Output -and $Restore) { throw 'Backup operation failed: backup and restore cannot be used together' }
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'Backup operation failed: Docker is required' }
& docker compose version *> $null
if ($LASTEXITCODE -ne 0) { throw 'Backup operation failed: Docker Compose v2 or newer is required' }
$composeArgs = @('--project-directory', $root, '--env-file', $EnvFile, '--project-name', $ProjectName, '-f', (Join-Path $root 'docker-compose.yml'))
if ($Restore) {
    if (-not $ConfirmRestore) { throw 'Backup operation failed: restore requires -ConfirmRestore' }
    if (-not (Test-Path -LiteralPath $Restore -PathType Leaf)) { throw "Backup operation failed: backup file not found: $Restore" }
    if ((Get-Item -LiteralPath $Restore).Length -eq 0) { throw 'Backup operation failed: backup file is empty' }
    & docker compose @composeArgs exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot openwater' < $Restore
    if ($LASTEXITCODE -ne 0) { throw 'Backup operation failed: database restore failed' }
    Write-Host "Restored database from $Restore"
    exit 0
}
if ($ConfirmRestore) { throw 'Backup operation failed: -ConfirmRestore is only valid with -Restore' }
$parent = Split-Path -Parent ([IO.Path]::GetFullPath($Output))
New-Item -ItemType Directory -Force -Path $parent | Out-Null
& docker compose @composeArgs exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump --single-transaction --routines --triggers -uroot openwater' > $Output
if ($LASTEXITCODE -ne 0 -or (Get-Item -LiteralPath $Output).Length -eq 0) { throw 'Backup operation failed: backup output is empty or mysqldump failed' }
Write-Host "Created database backup: $Output"
