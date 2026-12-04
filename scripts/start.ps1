param(
    [switch]$InitOnly,
    [string]$EnvFile = (Join-Path $PSScriptRoot '../.env')
)
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$EnvFile = [IO.Path]::GetFullPath($EnvFile)

function New-Secret {
    $bytes = New-Object byte[] 32
    $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $generator.GetBytes($bytes) } finally { $generator.Dispose() }
    return [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
}

if (-not (Test-Path -LiteralPath $EnvFile)) {
    $lines = @(
        '# Local configuration. Never commit this file.'
        'MYSQL_USER=openwater_app'
        ('MYSQL_PASSWORD=' + (New-Secret))
        ('MYSQL_ROOT_PASSWORD=' + (New-Secret))
        ('WATER_JWT_SECRET=' + (New-Secret))
        'WEB_PORT=8088'
        'WEB_BIND_ADDRESS=127.0.0.1'
    )
    $bytes = (New-Object Text.UTF8Encoding($false)).GetBytes(($lines -join "`n") + "`n")
    $stream = [IO.File]::Open($EnvFile, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write, [IO.FileShare]::None)
    try { $stream.Write($bytes, 0, $bytes.Length) } finally { $stream.Dispose() }
    Remove-Variable lines, bytes
    Write-Host "Created configuration: $EnvFile"
} else {
    Write-Host "Using existing configuration: $EnvFile"
}

function Get-EnvValue([string]$Key) {
    $pattern = '^' + [regex]::Escape($Key) + '=(.*)$'
    foreach ($line in Get-Content -LiteralPath $EnvFile) {
        if ($line -match $pattern) { $value = $Matches[1] }
    }
    if ($null -eq $value) { return '' }
    return $value.TrimEnd("`r")
}
function Test-Configuration {
    foreach ($key in @('MYSQL_USER', 'MYSQL_PASSWORD', 'MYSQL_ROOT_PASSWORD', 'WATER_JWT_SECRET')) {
        if ([string]::IsNullOrEmpty((Get-EnvValue $key))) { throw "Invalid configuration: $key must be non-empty." }
    }
    $jwt = Get-EnvValue 'WATER_JWT_SECRET'
    if ($jwt.Length -lt 32) { throw 'Invalid configuration: WATER_JWT_SECRET must contain at least 32 characters.' }
    $port = Get-EnvValue 'WEB_PORT'
    if ($port -and ($port -notmatch '^\d+$' -or [int]$port -lt 1 -or [int]$port -gt 65535)) {
        throw 'Invalid configuration: WEB_PORT must be an integer from 1 to 65535.'
    }
}
Test-Configuration

if ($InitOnly) { exit 0 }
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'Docker with Compose v2 or newer is required.' }
& docker compose version | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Install Docker Compose v2 or newer.' }
& docker info *> $null
if ($LASTEXITCODE -ne 0) { throw 'Start Docker before running this script.' }
& docker compose --project-directory $root --env-file $EnvFile -f (Join-Path $root 'docker-compose.yml') up --build -d --wait --wait-timeout 240
if ($LASTEXITCODE -ne 0) { throw 'OpenWater startup failed. Check docker compose ps and docker compose logs.' }
Write-Host 'OpenWater is ready. Default URL: http://127.0.0.1:8088 (WEB_PORT in your configuration).'
