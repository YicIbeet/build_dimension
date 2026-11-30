#requires -Version 5.1
<#
.SYNOPSIS
    build_dimension 发布流水线（唯一允许出包的途径）。
.DESCRIPTION
    1. 版本号三处一致核对：release.json / gradle.properties mod_version / BuildMetadata.MOD_VERSION
    2. 按 include 白名单暂存；生成 版本信息.md（本版内容 + 包内文件 SHA-256）
    3. 逐行扫描（fail-closed）：本机路径 / 工作区名 / 内部工具名 / TODO 命中即拒绝
    4. 打 zip 到 dist/
.EXAMPLE
    powershell -NoProfile -ExecutionPolicy Bypass -File tools\release\make_release.ps1
#>
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path))
Set-Location $project

function Fail([string]$msg) {
    Write-Host "[release] 拒绝出包：$msg" -ForegroundColor Red
    exit 1
}

# ---- 1. 版本三处一致 ----
$release = Get-Content 'release.json' -Raw -Encoding UTF8 | ConvertFrom-Json
$version = [string]$release.version
$props = @{}
Get-Content 'gradle.properties' -Encoding UTF8 | ForEach-Object {
    if ($_ -match '^\s*([^#=]+?)\s*=\s*(.*)$') { $props[$matches[1]] = $matches[2] }
}
$gradleVersion = $props['mod_version']
$metaPath = 'src\main\java\org\ibeet\builddimension\BuildMetadata.java'
if (-not (Test-Path $metaPath)) { Fail "找不到版本常量文件：$metaPath" }
$metaSrc = Get-Content $metaPath -Raw -Encoding UTF8
$codeVersion = ([regex]::Match($metaSrc, 'MOD_VERSION\s*=\s*"([^"]+)"')).Groups[1].Value
if ($gradleVersion -ne $version) { Fail "gradle.properties mod_version=$gradleVersion != release.json $version" }
if ($codeVersion -ne $version) { Fail "BuildMetadata.MOD_VERSION=$codeVersion != release.json $version" }
Write-Host "[release] 版本一致：$version"

# ---- 2. 暂存 ----
New-Item -ItemType Directory -Force 'dist' | Out-Null
$staging = Join-Path 'dist' "_staging_$version"
if (Test-Path $staging) { Remove-Item $staging -Recurse -Force }
New-Item -ItemType Directory -Force $staging | Out-Null

foreach ($item in $release.include) {
    $src = Join-Path $project ([string]$item)
    if (-not (Test-Path $src)) { Fail "include 项不存在：$item（先跑 build.cmd build --offline）" }
    Copy-Item $src (Join-Path $staging (Split-Path -Leaf $src))
}

$displayName = [string]$release.display_name
$displayNameZh = [string]$release.display_name_zh
$title = if ($displayNameZh) { "$displayName（$displayNameZh）" } else { $displayName }

$sb = New-Object System.Text.StringBuilder
[void]$sb.AppendLine("# 版本信息 —— $title")
[void]$sb.AppendLine()
[void]$sb.AppendLine("| 项 | 值 |")
[void]$sb.AppendLine("|---|---|")
[void]$sb.AppendLine("| 版本 | $version |")
[void]$sb.AppendLine("| 打包时间 | $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') |")
[void]$sb.AppendLine("| 依赖 | Minecraft $($release.dependencies.minecraft) / NeoForge $($release.dependencies.neoforge) |")
[void]$sb.AppendLine("| 游戏侧目录名 | $($release.dir_name) |")
[void]$sb.AppendLine("| 许可证 | $($release.license) |")
[void]$sb.AppendLine()
[void]$sb.AppendLine("## 本版内容")
[void]$sb.AppendLine()
foreach ($line in $release.summary) { [void]$sb.AppendLine("- $line") }
[void]$sb.AppendLine()
[void]$sb.AppendLine("## 包内文件")
[void]$sb.AppendLine()
[void]$sb.AppendLine("| 文件 | 大小（字节） | SHA-256 |")
[void]$sb.AppendLine("|---|---|---|")
$staged = Get-ChildItem $staging -File
foreach ($f in $staged) {
    $hash = (Get-FileHash $f.FullName -Algorithm SHA256).Hash
    [void]$sb.AppendLine("| $($f.Name) | $($f.Length) | $hash |")
}
Set-Content -Path (Join-Path $staging '版本信息.md') -Value $sb.ToString().TrimEnd() -Encoding UTF8

# ---- 3. 逐行扫描（fail-closed） ----
$forbiddenText = @($release.scan.forbidden_in_text_files)
$forbiddenJar = @($release.scan.forbidden_in_jar_entries)

Get-ChildItem $staging -File | ForEach-Object {
    $file = $_
    if ($file.Extension -eq '.jar') {
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        $zip = [System.IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($entry in $zip.Entries) {
                foreach ($pat in $forbiddenJar) {
                    if ($entry.FullName -like "*$pat*") {
                        Fail "jar 条目命中内部路径：$($entry.FullName)（模式 $pat）"
                    }
                }
            }
        } finally {
            $zip.Dispose()
        }
    } else {
        $lines = Get-Content $file.FullName -Encoding UTF8
        for ($i = 0; $i -lt $lines.Count; $i++) {
            foreach ($pat in $forbiddenText) {
                if ($lines[$i] -like "*$pat*") {
                    Fail "$($file.Name) 第 $($i + 1) 行命中禁词：$pat"
                }
            }
        }
    }
}
Write-Host "[release] 扫描通过（文本禁词 $($forbiddenText.Count) 条 / jar 条目禁词 $($forbiddenJar.Count) 条）"

# ---- 4. 打包 ----
$zipName = "$($release.dir_name)-$version.zip"
$zipPath = Join-Path 'dist' $zipName
if (Test-Path $zipPath) { Remove-Item $zipPath -Force }
Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::CreateFromDirectory(
    (Resolve-Path $staging).Path, (Join-Path (Resolve-Path 'dist') $zipName))
Remove-Item $staging -Recurse -Force

$jar = Get-Item ([string]$release.jar)
Write-Host "[release] 出包：$zipPath（$((Get-Item $zipPath).Length) B）"
Write-Host "[release] jar：$($jar.Name)（$($jar.Length) B，SHA-256 $((Get-FileHash $jar.FullName -Algorithm SHA256).Hash)）"
