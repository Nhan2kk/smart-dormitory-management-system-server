param([int]$Port = 55483, [string]$PostgresBin = 'C:\Program Files\PostgreSQL\18\bin', [switch]$ReuseDump)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$output = Join-Path $repo 'target/entity-refactor'
[IO.Directory]::CreateDirectory($output) | Out-Null
$settings = @{}
$envFile = Join-Path $repo '.env'
$envLines = if (Test-Path -LiteralPath $envFile) { [IO.File]::ReadAllLines($envFile) } else { @() }
foreach ($line in $envLines) {
    $value = $line.Trim()
    if ($value.StartsWith('#') -or -not $value.Contains('=')) { continue }
    $pair = $value.Split('=', 2)
    $settings[$pair[0].Trim()] = $pair[1].Trim().Trim('"').Trim("'")
}
foreach ($name in @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD')) {
    $override = [Environment]::GetEnvironmentVariable($name)
    if ($null -ne $override) { $settings[$name] = $override }
    if (-not $settings.ContainsKey($name)) { throw "Missing $name" }
}
$uri = [Uri]$settings['DB_URL'].Substring(5)
$dump = Join-Path $output 'phase2-public.dump'
$oldPassword = $env:PGPASSWORD
$oldSslMode = $env:PGSSLMODE
try {
    if (-not $ReuseDump -or -not (Test-Path -LiteralPath $dump)) {
        $env:PGPASSWORD = $settings['DB_PASSWORD']
        $env:PGSSLMODE = 'require'
        & (Join-Path $PostgresBin 'pg_dump.exe') --host=$($uri.Host) --port=$($uri.Port) --username=$($settings['DB_USERNAME']) --dbname=$($uri.AbsolutePath.TrimStart('/')) --schema=public --no-owner --no-privileges --format=custom --file=$dump 2> (Join-Path $output 'clone-dump.log')
        if ($LASTEXITCODE -ne 0) { throw 'Read-only dump failed; details are in the ignored target/entity-refactor/clone-dump.log' }
    }
} finally {
    $env:PGPASSWORD = $oldPassword
    $env:PGSSLMODE = $oldSslMode
}
$cluster = Join-Path $output 'pgdata-local'
& (Join-Path $PostgresBin 'pg_ctl.exe') -D $cluster status *> $null
if ($LASTEXITCODE -ne 0) {
    & (Join-Path $PostgresBin 'pg_ctl.exe') -D $cluster -l (Join-Path $output 'postgres.log') -o "-h 127.0.0.1 -p $Port" -w start
    if ($LASTEXITCODE -ne 0) { throw 'Local test cluster did not start' }
}
$database = 'entity_phase_two_clone_' + (Get-Date -Format 'yyyyMMddHHmmss')
& (Join-Path $PostgresBin 'createdb.exe') -h 127.0.0.1 -p $Port -U entity_test $database
if ($LASTEXITCODE -ne 0) { throw 'Could not create isolated clone database' }
# This is a newly created, empty database on localhost, never the source database.
& (Join-Path $PostgresBin 'psql.exe') -h 127.0.0.1 -p $Port -U entity_test -d $database -v ON_ERROR_STOP=1 -c 'DROP SCHEMA public;'
if ($LASTEXITCODE -ne 0) { throw 'Could not prepare the empty local clone schema' }
& (Join-Path $PostgresBin 'pg_restore.exe') -h 127.0.0.1 -p $Port -U entity_test -d $database --no-owner --no-privileges --exit-on-error $dump 2> (Join-Path $output 'clone-restore.log')
if ($LASTEXITCODE -ne 0) { throw 'Clone restore failed; inspect the ignored clone-restore.log' }
$result = @{ database = $database; port = $Port; jdbcUrl = "jdbc:postgresql://127.0.0.1:$Port/$database"; sourceReadOnly = $true }
$result | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $output 'phase2-clone.json')
$result | ConvertTo-Json
