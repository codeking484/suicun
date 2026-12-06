param(
    [string]$ApkPath,
    [string]$NotesPath,
    [switch]$ValidateOnly
)

$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
$headers = $null
$inspectionDirectory = $null
$previousInteractive = $env:GCM_INTERACTIVE
$newline = [string][char]10
Push-Location $projectRoot
try {
    $origin = (& git remote get-url origin).Trim()
    if ($LASTEXITCODE -ne 0 -or $origin -notmatch '^https://github\.com/([^/]+)/([^/]+?)(?:\.git)?/?$') {
        throw 'origin must use an HTTPS github.com repository URL.'
    }
    $owner = $Matches[1]
    $repository = $owner + '/' + $Matches[2]
    $api = 'https://api.github.com/repos/' + $repository
    $commit = (& git rev-parse HEAD).Trim()
    if ($LASTEXITCODE -ne 0) { throw 'A committed Git checkout is required.' }
    if ((& git status --porcelain)) { throw 'Commit or remove uncommitted changes before releasing.' }
    $configText = Get-Content -LiteralPath 'app/build.gradle.kts' -Raw
    if ($configText -notmatch 'versionName\s*=\s*"([0-9]+\.[0-9]+\.[0-9]+)"') { throw 'Use a stable versionName such as 1.0.1.' }
    $version = $Matches[1]
    if ($configText -notmatch 'versionCode\s*=\s*(\d+)') { throw 'versionCode was not found.' }
    $versionCode = [int]$Matches[1]
    $tag = 'v' + $version
    if (-not $NotesPath) { $NotesPath = Join-Path $projectRoot ('release-notes/' + $version + '.md') }
    $notes = Get-Content -LiteralPath $NotesPath -Raw -Encoding UTF8
    if ([string]::IsNullOrWhiteSpace($notes)) { throw 'Release notes must not be empty.' }

    $toolConfig = $null
    if (Test-Path -LiteralPath 'toolchain.local.json') {
        $toolConfig = Get-Content -LiteralPath 'toolchain.local.json' -Raw | ConvertFrom-Json
        if (Test-Path -LiteralPath $toolConfig.javaHome) { $env:JAVA_HOME = $toolConfig.javaHome }
        if ($toolConfig.gradleUserHome) { $env:GRADLE_USER_HOME = $toolConfig.gradleUserHome }
    }
    $properties = @{}
    if (Test-Path -LiteralPath 'local.properties') {
        Get-Content -LiteralPath 'local.properties' | ForEach-Object {
            if ($_ -match '^\s*([^#!][^=]*?)\s*=\s*(.*)$') { $properties[$Matches[1]] = $Matches[2].Replace('\:', ':').Replace('\\', '\') }
        }
    }
    $sdk = $properties['sdk.dir']
    if (-not $sdk) { $sdk = $env:ANDROID_HOME }
    if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
    if (-not $sdk) { throw 'Configure sdk.dir in local.properties or ANDROID_HOME.' }
    $buildTools = Get-ChildItem -LiteralPath (Join-Path $sdk 'build-tools') -Directory |
        Where-Object { $_.Name -match '^\d+\.\d+\.\d+$' } |
        Sort-Object { [version]$_.Name } -Descending | Select-Object -First 1
    if (-not $buildTools) { throw 'Android SDK Build Tools are required.' }
    if (-not $ApkPath) {
        if (-not (Test-Path -LiteralPath 'signing.properties')) { throw 'Configure the original release signing key before building.' }
        $gradle = Join-Path $projectRoot 'gradlew.bat'
        if ($toolConfig -and $toolConfig.gradleExecutable) { $gradle = $toolConfig.gradleExecutable }
        & $gradle :app:testDebugUnitTest :app:assembleRelease :app:lintRelease --console plain
        if ($LASTEXITCODE -ne 0) { throw 'Build, tests or lint failed. Nothing was published.' }
        $appBuild = Join-Path $projectRoot 'app/build'
        if ($properties['suicun.buildRoot']) { $appBuild = Join-Path $properties['suicun.buildRoot'] 'app' }
        $ApkPath = Join-Path $appBuild 'outputs/apk/release/app-release.apk'
    }
    $ApkPath = (Resolve-Path -LiteralPath $ApkPath).Path
    $inspectionApk = $ApkPath
    if ($ApkPath -match '[^\x00-\x7F]') {
        $inspectionDirectory = Join-Path ([IO.Path]::GetTempPath()) ('suicun-release-' + [Guid]::NewGuid().ToString('N'))
        if ($inspectionDirectory -match '[^\x00-\x7F]') { throw 'Set TEMP to an ASCII-only directory for Android SDK tools.' }
        New-Item -ItemType Directory -Path $inspectionDirectory | Out-Null
        $inspectionApk = Join-Path $inspectionDirectory 'release.apk'
        Copy-Item -LiteralPath $ApkPath -Destination $inspectionApk
    }
    $signature = @(& (Join-Path $buildTools.FullName 'apksigner.bat') verify --verbose --print-certs $inspectionApk)
    if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
    $certificate = ($signature | Where-Object { $_ -match '^Signer #1 certificate SHA-256 digest:' } | Select-Object -First 1) -replace '^.*digest:\s*', ''
    if (-not $certificate) { throw 'APK signing certificate was not found.' }
    $badging = (& (Join-Path $buildTools.FullName 'aapt.exe') dump badging $inspectionApk) -join $newline
    if ($LASTEXITCODE -ne 0) { throw 'Could not inspect APK metadata.' }
    if ($badging -notmatch "package: name='cn\.suicun\.money' versionCode='(\d+)' versionName='([^']+)'") { throw 'Unexpected APK package.' }
    if ([int]$Matches[1] -ne $versionCode -or $Matches[2] -ne $version) { throw 'APK version does not match the committed source.' }
    if ($badging -match 'application-debuggable|android\.permission\.INTERNET') { throw 'Release APK must be non-debuggable and offline.' }
    $hash = (Get-FileHash -LiteralPath $ApkPath -Algorithm SHA256).Hash.ToLowerInvariant()
    Write-Output "Validated APK: $version (versionCode $versionCode), SHA-256 $hash"
    if ($ValidateOnly) { return }

    $branch = (& git branch --show-current).Trim()
    if (-not $branch) { throw 'Release from a local branch that is already pushed to origin.' }
    $remoteBranch = & git ls-remote --exit-code origin ('refs/heads/' + $branch)
    if ($LASTEXITCODE -ne 0 -or ($remoteBranch -split '\s+')[0] -ne $commit) { throw 'Push this commit to origin before releasing.' }
    $env:GCM_INTERACTIVE = 'never'
    $credential = @((@('protocol=https', 'host=github.com', ('username=' + $owner), '', '') -join $newline) | git credential fill)
    if ($LASTEXITCODE -ne 0) { throw 'Log in first: git credential-manager github login --browser' }
    $passwordLine = $credential | Where-Object { $_.StartsWith('password=') } | Select-Object -First 1
    if (-not $passwordLine) { throw 'GitHub credentials were not available.' }
    $headers = @{ Authorization=('Bearer ' + $passwordLine.Substring(9)); Accept='application/vnd.github+json'; 'X-GitHub-Api-Version'='2022-11-28'; 'User-Agent'='Suicun-Release' }
    $credential = $null
    $passwordLine = $null
    function Invoke-GitHubJson([string]$Method, [string]$Uri, $Payload) {
        $json = $Payload | ConvertTo-Json -Depth 8 -Compress
        Invoke-RestMethod -Method $Method -Uri $Uri -Headers $headers -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($json))
    }
    function Get-OptionalGitHub([string]$Uri) {
        try { Invoke-RestMethod -Uri $Uri -Headers $headers }
        catch {
            if (-not $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 404) { throw }
            return $null
        }
    }
    $release = Get-OptionalGitHub ($api + '/releases/tags/' + $tag)
    if ($release -and -not $release.draft) { throw 'This version is already published. Increment the version instead of overwriting it.' }
    $latest = Get-OptionalGitHub ($api + '/releases/latest')
    if ($latest) {
        if ($latest.body -match 'versionCode:\s*(\d+)' -and $versionCode -le [int]$Matches[1]) {
            throw 'Increase versionCode above the latest published release to allow Android upgrades.'
        }
        if ($latest.body -match 'Signing certificate SHA-256:\s*([a-fA-F0-9]{64})' -and $certificate -ne $Matches[1]) {
            throw 'The signing certificate differs from the latest release. Use the original signing key.'
        }
    }
    $ref = Get-OptionalGitHub ($api + '/git/ref/tags/' + $tag)
    if ($ref) {
        if ($ref.object.type -ne 'commit' -or $ref.object.sha -ne $commit) { throw 'The existing tag points to different source. It will not be moved.' }
    } else {
        $null = Invoke-GitHubJson 'Post' ($api + '/git/refs') @{ ref=('refs/tags/' + $tag); sha=$commit }
    }
    $body = @($notes.Trim(), '', '## Build verification', '', "- versionCode: $versionCode", "- Source commit: $commit", "- APK SHA-256: $hash", "- Signing certificate SHA-256: $certificate", '') -join $newline
    if (-not $release) {
        $release = Invoke-GitHubJson 'Post' ($api + '/releases') @{ tag_name=$tag; target_commitish=$commit; name=('Suicun ' + $tag); body=$body; draft=$true; prerelease=$false }
    } else {
        $release = Invoke-GitHubJson 'Patch' ($api + '/releases/' + $release.id) @{ body=$body; name=('Suicun ' + $tag) }
    }
    $staging = Join-Path $projectRoot ('.release/' + $version)
    New-Item -ItemType Directory -Path $staging -Force | Out-Null
    $assetName = 'Suicun-' + $version + '.apk'
    $stagedApk = Join-Path $staging $assetName
    if ([IO.Path]::GetFullPath($ApkPath) -ne [IO.Path]::GetFullPath($stagedApk)) { Copy-Item -LiteralPath $ApkPath -Destination $stagedApk -Force }
    $checksumFile = Join-Path $staging 'SHA256SUMS.txt'
    [IO.File]::WriteAllText($checksumFile, ($hash + '  ' + $assetName + $newline), [Text.Encoding]::ASCII)
    $uploadBase = $release.upload_url -replace '\{.*$', ''
    if ($uploadBase -notmatch '^https://uploads\.github\.com/') { throw 'Unexpected asset upload endpoint.' }
    foreach ($file in @($stagedApk, $checksumFile)) {
        $name = [IO.Path]::GetFileName($file)
        $expectedHash = (Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash.ToLowerInvariant()
        $asset = $release.assets | Where-Object { $_.name -eq $name } | Select-Object -First 1
        if (-not $asset) {
            $type = if ($name.EndsWith('.apk')) { 'application/vnd.android.package-archive' } else { 'text/plain' }
            $asset = Invoke-RestMethod -Method Post -Uri ($uploadBase + '?name=' + [Uri]::EscapeDataString($name)) -Headers $headers -ContentType $type -InFile $file
        }
        if ($asset.state -ne 'uploaded' -or $asset.size -ne (Get-Item -LiteralPath $file).Length) { throw "Asset upload incomplete: $name. The release remains a draft." }
        if ($asset.digest) {
            if ($asset.digest -ne ('sha256:' + $expectedHash)) { throw "Asset checksum mismatch: $name. The existing asset was not overwritten." }
        } else {
            $downloadHeaders = $headers.Clone()
            $downloadHeaders.Accept = 'application/octet-stream'
            $download = Join-Path $staging ($name + '.verify')
            try { Invoke-WebRequest -Uri ($api + '/releases/assets/' + $asset.id) -Headers $downloadHeaders -OutFile $download -UseBasicParsing }
            finally { $downloadHeaders.Clear() }
            if ((Get-FileHash -LiteralPath $download -Algorithm SHA256).Hash.ToLowerInvariant() -ne $expectedHash) { throw "Asset checksum mismatch: $name." }
            Remove-Item -LiteralPath $download
        }
        Write-Output ("Verified uploaded asset: " + $name)
    }
    $published = Invoke-GitHubJson 'Patch' ($api + '/releases/' + $release.id) @{ draft=$false; make_latest='true' }
    $verified = Invoke-RestMethod -Uri ($api + '/releases/' + $published.id) -Headers $headers
    if ($verified.draft -or $verified.tag_name -ne $tag -or @($verified.assets).Count -lt 2) { throw 'Release publication verification failed.' }
    & git fetch origin ('refs/tags/' + $tag + ':refs/tags/' + $tag)
    if ($LASTEXITCODE -ne 0) { Write-Warning 'Release is published, but the local tag could not be fetched.' }
    Write-Output ('Published release: ' + $verified.html_url)
} finally {
    if ($headers) { $headers.Clear() }
    if ($inspectionDirectory -and (Test-Path -LiteralPath $inspectionDirectory)) {
        $temporaryApk = Join-Path $inspectionDirectory 'release.apk'
        if (Test-Path -LiteralPath $temporaryApk) { Remove-Item -LiteralPath $temporaryApk }
        Remove-Item -LiteralPath $inspectionDirectory
    }
    $credential = $null
    $passwordLine = $null
    $env:GCM_INTERACTIVE = $previousInteractive
    Pop-Location
}
