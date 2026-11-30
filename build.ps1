# NiSA桌面 —— 一键构建（版本化产物）
#
# 走仓库自带的 Gradle-free 构建链(tools/build_apk.ps1)，按 AndroidManifest 里的 versionName
# 另存一份带版本号的 APK。**历史版本一律保留**，方便日后溯源。
#
# 用法：build.cmd  或  powershell -File build.ps1
#       build.cmd -Force   重建同一版本（会覆盖已归档的同名 APK）
param([switch]$Force)
$ErrorActionPreference = 'Stop'

$proj = Join-Path $PSScriptRoot 'launcher'
# 交付副本（可选）：留空 = 不往任何外部目录投递，产物只在工程内 build/out。
# 交付目录默认为空：产物只落在工程内 build/out。
$delivery = ''

# ---- 读版本号 ----
$manifestPath = Join-Path $proj 'app\src\main\AndroidManifest.xml'
if (-not (Test-Path $manifestPath)) { throw "找不到 manifest: $manifestPath" }
[xml]$mf = Get-Content $manifestPath -Encoding UTF8
$ver  = $mf.manifest.versionName
$code = $mf.manifest.versionCode
Write-Host ""
Write-Host "==== NiSA桌面  v$ver  (versionCode $code) ===="
Write-Host ""

# ---- 路径 + 防覆盖闸门（**必须在构建之前**）----
# 闸门放在构建后面就晚了：共用构建链会先把不带版本号的中间产物拷进交付目录，
# 闸门再报错就留下一个脏文件（v1.4.0 时踩过这个坑）。
$stamp    = "NisaLauncher_v$ver.apk"
$projOut  = Join-Path $proj 'build\out'
$src      = Join-Path $projOut 'NisaLauncher.apk'
$projApk  = Join-Path $projOut $stamp
$delivApk = if ($delivery) { Join-Path $delivery $stamp } else { '' }

if ((Test-Path $projApk) -and -not $Force) {
    throw "v$ver 的产物已存在，拒绝构建：$projApk`n" +
          "  · 改过代码 -> 请先把 AndroidManifest 的 versionCode/versionName +1；`n" +
          "  · 只是想重建同一版本 -> 加 -Force"
}

# ---- 把「当前版本 + 上一版本」的 CHANGELOG 段落打进 APK assets（设置 → 关于/更新记录）----
# v2.1.2：按用户要求保留最近两次更新内容；生成文件不入库（.gitignore）。
$assets = Join-Path $proj 'app\src\main\assets'
New-Item -ItemType Directory -Force -Path $assets | Out-Null
$clPath = Join-Path $PSScriptRoot 'CHANGELOG.md'
$clLines = [System.IO.File]::ReadAllLines($clPath, [System.Text.Encoding]::UTF8)
# v2.7.4 修：原来按「当前版本号」去找小节，但 CHANGELOG 是构建**之后**才写的，
# 每次构建都找不到 -> 打进 APK 的只有一行 "v2.7.3"，设置页里看着就是空白。
# 改成取 CHANGELOG 最上面的 N 个版本小节（文件本身是最新在前），与版本号是否已写无关。
$CHANGELOG_SECTIONS = 4
$startIdx = -1
for ($i = 0; $i -lt $clLines.Count; $i++) {
    if ($clLines[$i] -match '^##\s+v\d') { $startIdx = $i; break }
}
if ($startIdx -ge 0) {
    $hdrSeen = 0; $endIdx = $clLines.Count
    for ($i = $startIdx + 1; $i -lt $clLines.Count; $i++) {
        if ($clLines[$i] -match '^##\s+v\d') {
            $hdrSeen++
            if ($hdrSeen -eq $CHANGELOG_SECTIONS) { $endIdx = $i; break }
        }
    }
    $section = ($clLines[$startIdx..($endIdx - 1)] -join "`r`n").Trim()
    $section = "当前版本 v$ver ($code)`r`n`r`n" + $section
} else {
    $section = "当前版本 v$ver ($code)`r`n`r`n（仓库里还没有 CHANGELOG.md）"
}
$section = [regex]::Replace($section, '(?s)\s*---\s*$', '')
[IO.File]::WriteAllText((Join-Path $assets 'changelog.txt'),
        $section + "`r`n", (New-Object System.Text.UTF8Encoding($false)))

# ---- 共用构建链（产出 NisaLauncher.apk，并拷到交付目录）----
& (Join-Path $PSScriptRoot 'tools\build_apk.ps1') -Project $proj -OutName NisaLauncher

if (-not (Test-Path $src)) { throw "构建产物不见了: $src" }

# ---- 另存为带版本号的副本，删掉不带版本号的中间产物 ----
Copy-Item $src $projApk  -Force
$delivered = $false
if ($delivery -and (Test-Path $delivery)) {
    Copy-Item $src $delivApk -Force
    $delivered = $true
}
Remove-Item $src -Force
if ($delivered) {
    Remove-Item (Join-Path $delivery 'NisaLauncher.apk') -Force -ErrorAction SilentlyContinue
}

$kb = [math]::Round((Get-Item $projApk).Length / 1KB, 1)
Write-Host ""
Write-Host "版本化产物（历史保留，不覆盖）："
Write-Host "  $projApk   ($kb KB)"
if ($delivered) { Write-Host "  $delivApk" }
Write-Host ""
Write-Host "提醒：改完代码记得把 AndroidManifest 的 versionCode / versionName +1，"
Write-Host "      并在 CHANGELOG.md 记一条，否则两个版本会撞名。"
