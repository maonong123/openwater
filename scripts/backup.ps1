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
if ($Help) {
    Write-Host 'Usage: scripts/backup.ps1 -Output FILE'
    Write-Host '       scripts/backup.ps1 -Restore FILE -ConfirmRestore'
    exit 0
}
if ([string]::IsNullOrWhiteSpace($Output) -and [string]::IsNullOrWhiteSpace($Restore)) { throw 'Backup operation failed: specify -Output FILE or -Restore FILE' }
if ($Output -and $Restore) { throw 'Backup operation failed: backup and restore cannot be used together' }
if ($Restore) {
    if (-not $ConfirmRestore) { throw 'Backup operation failed: restore requires -ConfirmRestore' }
    $Restore = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Restore)
    if (-not (Test-Path -LiteralPath $Restore -PathType Leaf)) { throw "Backup operation failed: backup file not found: $Restore" }
    if ((Get-Item -LiteralPath $Restore).Length -eq 0) { throw 'Backup operation failed: backup file is empty' }
} else {
    if ($ConfirmRestore) { throw 'Backup operation failed: -ConfirmRestore is only valid with -Restore' }
    $Output = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Output)
    if (Test-Path -LiteralPath $Output) { throw 'Backup operation failed: backup output already exists' }
}
$EnvFile = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($EnvFile)
if (-not (Test-Path -LiteralPath $EnvFile -PathType Leaf)) { throw "Backup operation failed: configuration file not found: $EnvFile" }
$docker = Get-Command docker -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $docker) { throw 'Backup operation failed: Docker is required' }
& $docker.Source compose version *> $null
if ($LASTEXITCODE -ne 0) { throw 'Backup operation failed: Docker Compose v2 or newer is required' }
$composeArgs = @('compose', '--project-directory', $root, '--env-file', $EnvFile, '--project-name', $ProjectName, '-f', (Join-Path $root 'docker-compose.yml'), 'exec', '-T', 'mysql', 'sh', '-c')

function Invoke-DatabaseProcess([string]$Command, [IO.Stream]$InputStream, [IO.Stream]$OutputStream) {
    $start = New-Object Diagnostics.ProcessStartInfo
    $start.FileName = $docker.Source
    $start.UseShellExecute = $false
    $start.RedirectStandardInput = $true
    $start.RedirectStandardOutput = $true
    # Windows PowerShell 5.1 没有 ArgumentList，按原生进程规则引用每个参数。
    $quoted = foreach ($argument in ($composeArgs + $Command)) {
        '"' + [regex]::Replace([regex]::Replace($argument, '(\\*)"', '$1$1\"'), '(\\+)$', '$1$1') + '"'
    }
    $start.Arguments = $quoted -join ' '
    $process = New-Object Diagnostics.Process
    $process.StartInfo = $start
    try {
        # .NET Framework 的进程输入写入器沿用 Console.InputEncoding，避免初始化时注入 BOM。
        $inputEncoding = [Console]::InputEncoding
        try {
            [Console]::InputEncoding = New-Object Text.UTF8Encoding($false)
            if (-not $process.Start()) { throw 'Backup operation failed: cannot start Docker' }
            $stdin = $process.StandardInput
        } finally {
            [Console]::InputEncoding = $inputEncoding
        }
        $sink = if ($OutputStream) { $OutputStream } else { [IO.Stream]::Null }
        $copy = $process.StandardOutput.BaseStream.CopyToAsync($sink)
        try {
            if ($InputStream) { $InputStream.CopyTo($stdin.BaseStream) }
        } finally {
            $stdin.Close()
        }
        $copy.GetAwaiter().GetResult()
        $process.WaitForExit()
        if ($process.ExitCode -ne 0) { throw 'Backup operation failed: database command failed' }
    } finally {
        $process.Dispose()
    }
}

if ($Restore) {
    $inputStream = [IO.File]::OpenRead($Restore)
    try {
        Invoke-DatabaseProcess 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot openwater' $inputStream $null
    } finally {
        $inputStream.Dispose()
    }
    Write-Host "Restored database from $Restore"
    exit 0
}
$parent = [IO.Path]::GetDirectoryName($Output)
[IO.Directory]::CreateDirectory($parent) | Out-Null
$temporary = Join-Path $parent ('.openwater-backup.' + [Guid]::NewGuid().ToString('N') + '.tmp')
try {
    $outputStream = [IO.File]::Open($temporary, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write, [IO.FileShare]::None)
    try {
        Invoke-DatabaseProcess 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump --single-transaction --routines --triggers -uroot openwater' $null $outputStream
    } finally {
        $outputStream.Dispose()
    }
    if ((Get-Item -LiteralPath $temporary).Length -eq 0) { throw 'Backup operation failed: backup output is empty' }
    # 同目录移动默认拒绝覆盖，不存在预检查后的覆盖窗口。
    [IO.File]::Move($temporary, $Output)
} finally {
    if (Test-Path -LiteralPath $temporary) { Remove-Item -LiteralPath $temporary -Force }
}
Write-Host "Created database backup: $Output"
