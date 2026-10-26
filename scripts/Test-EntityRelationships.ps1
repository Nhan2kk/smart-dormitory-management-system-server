param(
    [ValidateRange(1024, 65535)][int]$Port = 55483,
    [switch]$Offline,
    [switch]$KeepDatabase
)

$ErrorActionPreference = 'Stop'
$serverRoot = Split-Path -Parent $PSScriptRoot
$testDirectory = Join-Path $serverRoot 'target/entity-relationship-test'
$previousTestPort = [Environment]::GetEnvironmentVariable('SDMS_MAPPING_TEST_PORT', 'Process')
$composeStarted = $false

function Invoke-CheckedDocker {
    param([string[]]$DockerArguments)
    & docker @DockerArguments
    if ($LASTEXITCODE -ne 0) { throw "Docker command failed with exit code $LASTEXITCODE" }
}

Push-Location $serverRoot
try {
    New-Item -ItemType Directory -Path $testDirectory -Force | Out-Null
    $emptyEnvironment = Join-Path $testDirectory 'empty.env'
    Set-Content -LiteralPath $emptyEnvironment -Value '# Intentionally empty: never load the deployment .env.' -Encoding ascii
    $env:SDMS_MAPPING_TEST_PORT = "$Port"
    $composeArguments = @('compose', '--env-file', $emptyEnvironment, '-p', 'sdms-relationship-retest',
        '-f', (Join-Path $serverRoot 'compose.relationship-test.yaml'))
    Invoke-CheckedDocker ($composeArguments + @('up', '-d', '--wait'))
    $composeStarted = $true

    $databaseExists = & docker @composeArguments exec -T postgres psql -U mapping_test -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname='mapping_upgrade_test'"
    if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect the isolated PostgreSQL test database' }
    if (($databaseExists -join '').Trim() -ne '1') {
        Invoke-CheckedDocker ($composeArguments + @('exec', '-T', 'postgres', 'createdb', '-U', 'mapping_test', 'mapping_upgrade_test'))
    }

    $mavenArguments = @('-q')
    if ($Offline) { $mavenArguments += '-o' }
    $agentDirectory = Join-Path $env:USERPROFILE '.m2/repository/net/bytebuddy/byte-buddy-agent'
    $agent = Get-ChildItem -LiteralPath $agentDirectory -Filter '*.jar' -Recurse -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch '-(sources|javadoc)\.jar$' } |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $agent) {
        & (Join-Path $serverRoot 'mvnw.cmd') @mavenArguments '-DskipTests' 'test-compile'
        if ($LASTEXITCODE -ne 0) { throw 'Cannot prepare test dependencies' }
        $agent = Get-ChildItem -LiteralPath $agentDirectory -Filter '*.jar' -Recurse |
            Where-Object { $_.Name -notmatch '-(sources|javadoc)\.jar$' } |
            Sort-Object LastWriteTime -Descending | Select-Object -First 1
    }
    if (-not $agent) { throw 'Byte Buddy agent was not found in the Maven cache' }
    $mavenArguments += @(
        "-Dmapping.test.api.jdbc-url=jdbc:postgresql://127.0.0.1:$Port/mapping_api_test",
        '-Dmapping.test.api.username=mapping_test',
        '-Dmapping.test.api.password=mapping-test-only',
        '-Dmapping.test.api.driver=org.postgresql.Driver',
        '-Dmapping.test.api.dialect=org.hibernate.dialect.PostgreSQLDialect',
        "-Dmapping.test.upgrade.jdbc-url=jdbc:postgresql://127.0.0.1:$Port/mapping_upgrade_test",
        ('-DargLine=-javaagent:"{0}"' -f $agent.FullName),
        'test'
    )
    & (Join-Path $serverRoot 'mvnw.cmd') @mavenArguments
    if ($LASTEXITCODE -ne 0) { throw "Relationship regression tests failed with exit code $LASTEXITCODE" }
} finally {
    if ($composeStarted -and -not $KeepDatabase) {
        # This project has only the disposable test PostgreSQL service and no production volumes.
        & docker @composeArguments down --volumes
    }
    [Environment]::SetEnvironmentVariable('SDMS_MAPPING_TEST_PORT', $previousTestPort, 'Process')
    Pop-Location
}
