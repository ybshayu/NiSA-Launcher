# NiSA launcher - one-shot release
#
# Usage:
#   powershell -NoProfile -ExecutionPolicy Bypass -File .\release.ps1 `
#       -Version 2.0.2 -Title "Settings About/Changelog" -Notes "..." [-DryRun] [-NoPush]
#
# It bumps versionCode (+1) and versionName, inserts a CHANGELOG section,
# builds the versioned APK, commits/tags/pushes, and creates a GitHub Release
# with the APK attached.
param(
    [Parameter(Mandatory = $true)][string]$Version,
    [string]$Title = "",
    [string]$TitleFile = "",
    [string]$Notes = "",
    [string]$NotesFile = "",
    [switch]$DryRun,
    [switch]$NoPush
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$manifest = Join-Path $root 'launcher\app\src\main\AndroidManifest.xml'
$changelog = Join-Path $root 'CHANGELOG.md'
$utf8 = New-Object System.Text.UTF8Encoding($false)

if ($TitleFile) {
    $TitlePath = (Resolve-Path $TitleFile).Path
    $Title = [IO.File]::ReadAllText($TitlePath, $utf8).Trim()
}
if (-not $Title -or $Title.Trim().Length -eq 0) {
    throw "Title or TitleFile is required"
}
if ($NotesFile) {
    $NotesPath = (Resolve-Path $NotesFile).Path
    $Notes = [IO.File]::ReadAllText($NotesPath, $utf8)
}
if (-not $Notes -or $Notes.Trim().Length -eq 0) {
    throw "Notes or NotesFile is required"
}

if ($Version -notmatch '^\d+\.\d+\.\d+$') {
    throw "Version must be x.y.z (got '$Version')"
}
if (-not (Test-Path $manifest)) { throw "Manifest not found: $manifest" }
if (-not (Test-Path $changelog)) { throw "CHANGELOG not found: $changelog" }

$branch = (& git branch --show-current).Trim()
if ($branch -ne 'main') {
    throw "Release must run on main (current: $branch)"
}
& git remote get-url origin *> $null
if ($LASTEXITCODE -ne 0) { throw "git remote 'origin' is not configured" }

$tag = "v$Version"
& git rev-parse -q --verify "refs/tags/$tag" *> $null
if ($LASTEXITCODE -eq 0) { throw "Tag $tag already exists locally" }

$mf = [IO.File]::ReadAllText($manifest, $utf8)
if ($mf -notmatch 'android:versionCode="(\d+)"') { throw "versionCode not found" }
$oldCode = [int]$Matches[1]
if ($mf -notmatch 'android:versionName="([^"]+)"') { throw "versionName not found" }
$oldVer = $Matches[1]
$newCode = $oldCode + 1
$today = (Get-Date).ToString('yyyy-MM-dd')

Write-Host ""
Write-Host "==== Release v$Version ===="
Write-Host "  version: $oldVer ($oldCode) -> $Version ($newCode)"
Write-Host "  title  : $Title"
Write-Host "  branch : $branch"
Write-Host ""

if ($DryRun) {
    Write-Host "DRY RUN: no files changed."
    Write-Host "Would: update manifest, insert CHANGELOG, build APK,"
    Write-Host "       commit, tag $tag, push main+tags, create GitHub Release."
    exit 0
}

if (-not $NoPush) {
    & gh auth status *> $null
    if ($LASTEXITCODE -ne 0) { throw "gh is not authenticated; run 'gh auth login' first" }
}

# ---- 1. bump manifest ----
$mf2 = [regex]::Replace($mf, 'android:versionCode="\d+"', 'android:versionCode="' + $newCode + '"')
$mf2 = [regex]::Replace($mf2, 'android:versionName="[^"]+"', 'android:versionName="' + $Version + '"')
[IO.File]::WriteAllText($manifest, $mf2, $utf8)

# ---- 2. insert CHANGELOG section before the first "## v" ----
$cl = [IO.File]::ReadAllText($changelog, $utf8)
$pos = $cl.IndexOf('## v')
if ($pos -lt 0) { throw "CHANGELOG.md does not contain a '## v' heading" }
$dash = [char]0x2014
$section = "## v$Version $dash $today $dash $Title`r`n`r`n$Notes`r`n`r`n---`r`n`r`n"
$cl2 = $cl.Substring(0, $pos) + $section + $cl.Substring($pos)
[IO.File]::WriteAllText($changelog, $cl2, $utf8)

# ---- 3. build (build.ps1 also packages CHANGELOG into assets) ----
& (Join-Path $root 'build.ps1')
$apk = Join-Path $root "launcher\build\out\NisaLauncher_v$Version.apk"
if (-not (Test-Path $apk)) { throw "APK not found after build: $apk" }

# ---- 4. commit + tag ----
& git add -A
& git commit -m "v${Version}: $Title"
& git tag -a $tag -m "v${Version}: $Title"

if ($NoPush) {
    Write-Host "NoPush: commit and tag created locally; push/release skipped."
    exit 0
}

# ---- 5. push (repo-local proxy is honored by git) ----
& git push origin main
& git push origin --tags

# ---- 6. GitHub Release with APK ----
$proxy = (& git config --local --get http.proxy)
if ($proxy) {
}
$notesFile = Join-Path $env:TEMP "nisa-release-$Version.md"
[IO.File]::WriteAllText($notesFile, $Notes, $utf8)
& gh release create $tag $apk --title "v$Version - $Title" --notes-file $notesFile

Write-Host ""
Write-Host "DONE: v$Version"
Write-Host "  APK: $apk"
Write-Host "  Tag: $tag"