[CmdletBinding()]
param(
    [string]$TargetDir = "",
    [string]$ArchiveUrl = "https://github.com/shinchiro/mpv-winbuild-cmake/releases/download/20261204/mpv-x86_64-20261204-git-97f1d50712.7z",
    [string]$ExpectedSha256 = "6c80424a11a5efd1f08b2a444af4111eec2d480ee5eef0992c2103d5058a9325"
)

$ErrorActionPreference = "Stop"
if ([string]::IsNullOrWhiteSpace($TargetDir)) {
    $TargetDir = Join-Path $PSScriptRoot "..\..\build\mpv-stage"
}

function Resolve-SevenZip {
    $cmd = Get-Command 7z -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $defaultPath = "C:\Program Files\7-Zip\7z.exe"
    if (Test-Path $defaultPath) { return $defaultPath }
    throw "7-Zip (7z.exe) is required to extract $ArchiveUrl"
}

$resolvedTarget = [System.IO.Path]::GetFullPath($TargetDir)
$binDir = Join-Path $resolvedTarget "bin"
$cacheDir = Join-Path $resolvedTarget ".cache"
$archiveName = Split-Path -Path $ArchiveUrl -Leaf
$archivePath = Join-Path $cacheDir $archiveName
$extractDir = Join-Path $cacheDir "extracted"

New-Item -ItemType Directory -Force -Path $binDir, $cacheDir | Out-Null

$needDownload = $true
if (Test-Path $archivePath) {
    $existingHash = (Get-FileHash -Path $archivePath -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($existingHash -eq $ExpectedSha256.ToLowerInvariant()) {
        $needDownload = $false
    } else {
        Remove-Item -Force $archivePath
    }
}

if ($needDownload) {
    Write-Host "Downloading $ArchiveUrl ..."
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    Invoke-WebRequest -Uri $ArchiveUrl -OutFile $archivePath -UseBasicParsing
}

$actualHash = (Get-FileHash -Path $archivePath -Algorithm SHA256).Hash.ToLowerInvariant()
if ($actualHash -ne $ExpectedSha256.ToLowerInvariant()) {
    throw "SHA-256 verification failed for $archivePath. Expected: $ExpectedSha256, Actual: $actualHash"
}
Write-Host "Verified SHA-256: $actualHash"

if (Test-Path $extractDir) {
    Remove-Item -Recurse -Force $extractDir
}
New-Item -ItemType Directory -Force -Path $extractDir | Out-Null

$sevenZip = Resolve-SevenZip
& $sevenZip x -y "-o$extractDir" $archivePath | Out-Null
if ($LASTEXITCODE -ne 0) {
    throw "7z extraction failed with exit code $LASTEXITCODE"
}

$mpvExe = Get-ChildItem -Path $extractDir -Filter "mpv.exe" -Recurse | Select-Object -First 1
if (-not $mpvExe) {
    throw "mpv.exe not found inside extracted archive $archivePath"
}

$sourceDir = $mpvExe.Directory.FullName
Copy-Item -Path (Join-Path $sourceDir "*") -Destination $binDir -Recurse -Force

$stagedMpv = Join-Path $binDir "mpv.exe"
if (-not (Test-Path $stagedMpv)) {
    throw "Failed to stage mpv.exe at $stagedMpv"
}

Write-Host "Staged Windows mpv binary at $stagedMpv"
