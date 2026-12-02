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

if ($InitOnly) { exit 0 }
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'Docker with Compose v2 or newer is required.' }
& docker compose version | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Install Docker Compose v2 or newer.' }
& docker info *> $null
if ($LASTEXITCODE -ne 0) { throw 'Start Docker before running this script.' }
& docker compose --project-directory $root --env-file $EnvFile -f (Join-Path $root 'docker-compose.yml') up --build -d --wait --wait-timeout 240
if ($LASTEXITCODE -ne 0) { throw 'OpenWater startup failed. Check docker compose ps and docker compose logs.' }
Write-Host 'OpenWater is ready. Default URL: http://127.0.0.1:8088 (WEB_PORT in your configuration).'
