param([ValidateSet('run', 'test', 'package')][string]$Task = 'run')
$ErrorActionPreference = 'Stop'

if (-not $env:JAVA_HOME) {
    $env:JAVA_HOME = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User')
}
if (-not $env:JAVA_HOME -or -not (Test-Path "$env:JAVA_HOME\bin\javac.exe")) {
    throw 'JAVA_HOME must point to a JDK 21 directory.'
}
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"

$maven = Get-Command mvn.cmd -ErrorAction SilentlyContinue
$mavenPath = if ($maven) { $maven.Source } else {
    Get-ChildItem "$env:ProgramFiles\JetBrains\IntelliJ IDEA *\plugins\maven-plugin\lib\maven3\bin\mvn.cmd" -ErrorAction SilentlyContinue |
        Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
}
if (-not $mavenPath) { throw 'Maven was not found. Maven 3.9+ or IntelliJ Maven is required.' }

Push-Location $PSScriptRoot
try {
    switch ($Task) {
        'run' { & $mavenPath --no-transfer-progress spring-boot:run }
        'test' { & $mavenPath --no-transfer-progress test }
        'package' { & $mavenPath --no-transfer-progress package }
    }
    if ($LASTEXITCODE -ne 0) { throw "Maven command failed: $LASTEXITCODE" }
} finally { Pop-Location }
