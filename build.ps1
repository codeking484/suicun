param([switch]$Test, [switch]$Release)
$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
$localConfig = Join-Path $projectRoot 'toolchain.local.json'
$toolConfig = $null
if (Test-Path -LiteralPath $localConfig) {
    $toolConfig = Get-Content -LiteralPath $localConfig -Raw | ConvertFrom-Json
    if (Test-Path -LiteralPath $toolConfig.javaHome) { $env:JAVA_HOME = $toolConfig.javaHome }
    if ($toolConfig.gradleUserHome) { $env:GRADLE_USER_HOME = $toolConfig.gradleUserHome }
}
if (-not $env:JAVA_HOME) { throw 'Please install JDK 17 and set JAVA_HOME, or open this project in Android Studio.' }
$gradleCommand = Join-Path $projectRoot 'gradlew.bat'
if ($toolConfig -and (Test-Path -LiteralPath $toolConfig.gradleExecutable)) { $gradleCommand = $toolConfig.gradleExecutable }
$task = if ($Test) { ':app:testDebugUnitTest' } elseif ($Release) { ':app:assembleRelease' } else { ':app:assembleDebug' }
if ($Release -and -not (Test-Path -LiteralPath (Join-Path $projectRoot 'signing.properties'))) { throw 'Release signing is not configured. See README.md.' }
Push-Location $projectRoot
try {
    & $gradleCommand $task --console plain
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE" }
} finally { Pop-Location }
