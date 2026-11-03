param(
    [string]$JdbcUrl,
    [string]$DbUser,
    [switch]$UseConfiguredDatabase,
    [switch]$Apply,
    [switch]$BackupOnly,
    [switch]$ApplicationStopped,
    [string]$ConfirmTarget,
    [switch]$Offline,
    [string]$PostgresBin = 'C:\Program Files\PostgreSQL\18\bin'
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$settings = @{}
if ($UseConfiguredDatabase) {
    $envFile = Join-Path $repo '.env'
    if (Test-Path -LiteralPath $envFile) {
        foreach ($line in [IO.File]::ReadAllLines($envFile)) {
            if ($line.Trim().StartsWith('#') -or -not $line.Contains('=')) { continue }
            $pair = $line.Split('=', 2)
            $settings[$pair[0].Trim()] = $pair[1].Trim().Trim('"').Trim("'")
        }
    }
    foreach ($name in @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD')) {
        $override = [Environment]::GetEnvironmentVariable($name)
        if ($null -ne $override) { $settings[$name] = $override }
    }
    $JdbcUrl = $settings['DB_URL']; $DbUser = $settings['DB_USERNAME']
}
if (-not $JdbcUrl -or -not $DbUser) { throw 'Specify -JdbcUrl and -DbUser, or explicitly use -UseConfiguredDatabase' }
if (-not $JdbcUrl.StartsWith('jdbc:postgresql://')) { throw 'Only PostgreSQL JDBC URLs are accepted' }
$uri = [Uri]$JdbcUrl.Substring(5)
$port = if ($uri.Port -lt 0) { 5432 } else { $uri.Port }
$target = "$($uri.Host):$port$($uri.AbsolutePath)"
if ($uri.Host -notin @('127.0.0.1','localhost','::1')) {
    $account = [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($DbUser))).ToLowerInvariant().Substring(0,12)
    $target += "#account-$account"
}
if ($Apply -and $BackupOnly) { throw 'Use either -Apply or -BackupOnly' }
if ($Apply -and $ConfirmTarget -cne $target) { throw "Destructive reset requires -ConfirmTarget '$target'" }
if ($Apply -and -not $ApplicationStopped) { throw 'Stop the backend/workers first, then explicitly pass -ApplicationStopped' }
$password = if ($UseConfiguredDatabase) { $settings['DB_PASSWORD'] } else { [Environment]::GetEnvironmentVariable('RESET_DB_PASSWORD') }
if ($null -eq $password) { $password = '' }
$oldEnvironment = @{}
foreach ($name in @('RESET_DB_URL','RESET_DB_USERNAME','RESET_DB_PASSWORD','PGPASSWORD','PGSSLMODE')) {
    $oldEnvironment[$name] = [Environment]::GetEnvironmentVariable($name)
}
Push-Location $repo
try {
    $env:RESET_DB_URL = $JdbcUrl; $env:RESET_DB_USERNAME = $DbUser; $env:RESET_DB_PASSWORD = $password
    $mavenArgs = @('-q', '-DskipTests', 'compile', 'dependency:build-classpath', '-Dmdep.outputFile=target/reset/classpath.txt')
    if ($Offline) { $mavenArgs = @('-o') + $mavenArgs }
    & ./mvnw.cmd @mavenArgs
    if ($LASTEXITCODE -ne 0) { throw 'Compile/classpath preparation failed; no reset performed' }
    $classpath = 'target/classes;' + ([IO.File]::ReadAllText((Join-Path $repo 'target/reset/classpath.txt')).Trim())
    $mainClass = 'fit.se.smartdormitorymanagementsystemserver.maintenance.PostgresSeedReset'
    & java -cp $classpath $mainClass
    if ($LASTEXITCODE -ne 0) { throw 'Reset preflight refused the target; no reset performed' }
    if (-not $Apply -and -not $BackupOnly) { return }
    $backupDirectory = Join-Path $repo 'target/reset/backups'
    [IO.Directory]::CreateDirectory($backupDirectory) | Out-Null
    $backup = Join-Path $backupDirectory ((Get-Date -Format 'yyyyMMdd-HHmmssfff') + '-before-reset.dump')
    $env:PGPASSWORD = $password
    $env:PGSSLMODE = if ($uri.Host -in @('127.0.0.1','localhost','::1')) { 'prefer' } else { 'require' }
    & (Join-Path $PostgresBin 'pg_dump.exe') --host=$($uri.Host) --port=$port --username=$DbUser --dbname=$($uri.AbsolutePath.TrimStart('/')) --schema=public --format=custom --file=$backup
    if ($LASTEXITCODE -ne 0 -or (Get-Item -LiteralPath $backup).Length -eq 0) { throw 'Backup failed; reset cancelled' }
    Write-Output "Backup saved: $backup"
    if ($BackupOnly) { return }
    & java -cp $classpath $mainClass --apply "--confirm-target=$target"
    if ($LASTEXITCODE -ne 0) { throw 'Reset failed and transaction rolled back; retain the backup for review' }
} finally {
    foreach ($name in $oldEnvironment.Keys) { [Environment]::SetEnvironmentVariable($name, $oldEnvironment[$name]) }
    Pop-Location
}
