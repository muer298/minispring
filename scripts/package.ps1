# C 负责的交付/打包脚本（分工 D6：验证命令队列及打包脚本）。
# 流程：干净构建 -> 从 surefire 报告核对真实测试数 -> 生成源码包 -> 结构自检
#       -> 若设计文档存在再生成外层提交包（恰好两个文件）。
# 用法（项目根目录）：
#   powershell -ExecutionPolicy Bypass -File scripts/package.ps1 -GroupName 第三组
#   powershell -ExecutionPolicy Bypass -File scripts/package.ps1 -GroupName 第三组 -SkipBuild
param(
    [string]$GroupName = '小组',
    [string]$DesignDoc = 'MiniSpring项目设计文档.docx',
    [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

$root = Split-Path -Parent $PSScriptRoot
$dist = Join-Path $root 'dist'
$sourceZipName = 'MiniSpring源代码.zip'
$stage = Join-Path $dist '_stage_source'
$outerStage = Join-Path $dist '_stage_outer'

function New-ZipFromDirectory {
    param([string]$SourceDir, [string]$DestinationZip)
    if (Test-Path $DestinationZip) {
        Remove-Item -Path $DestinationZip -Force
    }
    # 使用 .NET API：条目使用标准 '/' 分隔符，跨平台解压安全
    [System.IO.Compression.ZipFile]::CreateFromDirectory(
            $SourceDir,
            $DestinationZip,
            [System.IO.Compression.CompressionLevel]::Optimal,
            $false)
}

Push-Location $root
try {
    # 1) 干净构建 + 真实测试数核对
    if (-not $SkipBuild) {
        & mvn clean verify
        if ($LASTEXITCODE -ne 0) {
            Write-Host ("[FAIL] Maven 构建失败，退出码 {0}" -f $LASTEXITCODE) -ForegroundColor Red
            exit $LASTEXITCODE
        }

        $reports = @(Get-ChildItem -Path $root -Recurse -Filter 'TEST-*.xml' -ErrorAction SilentlyContinue |
            Where-Object { $_.FullName -like '*surefire-reports*' })
        if ($reports.Count -eq 0) {
            Write-Host "[FAIL] 未找到 surefire 报告，测试可能没有执行" -ForegroundColor Red
            exit 1
        }
        $tests = 0
        $failures = 0
        $errors = 0
        $skipped = 0
        foreach ($report in $reports) {
            [xml]$xml = Get-Content -Path $report.FullName -Encoding UTF8
            $tests += [int]$xml.testsuite.tests
            $failures += [int]$xml.testsuite.failures
            $errors += [int]$xml.testsuite.errors
            $skipped += [int]$xml.testsuite.skipped
        }
        Write-Host ''
        Write-Host '=== 测试汇总（surefire 报告） ==='
        Write-Host ("Tests run: {0}, Failures: {1}, Errors: {2}, Skipped: {3}" -f $tests, $failures, $errors, $skipped)
        if ($tests -eq 0 -or $failures -gt 0 -or $errors -gt 0 -or $skipped -gt 0) {
            Write-Host "[FAIL] 存在失败、错误、跳过项或未执行任何测试" -ForegroundColor Red
            exit 1
        }
        Write-Host "[OK] 全部测试通过且无跳过项" -ForegroundColor Green
    }

    # 2) 生成源码包
    if (Test-Path $dist) {
        Remove-Item -Path $dist -Recurse -Force
    }
    New-Item -ItemType Directory -Path $dist | Out-Null
    New-Item -ItemType Directory -Path $stage | Out-Null
    $items = @('pom.xml', 'README.md', 'minispring-core', 'demo-venue', 'demo-library', 'minispring-tests', 'docs', 'scripts')
    foreach ($item in $items) {
        $source = Join-Path $root $item
        if (Test-Path $source) {
            Copy-Item -Path $source -Destination $stage -Recurse -Force
        }
    }
    Get-ChildItem -Path $stage -Recurse -Directory -Filter 'target' | Remove-Item -Recurse -Force
    Get-ChildItem -Path $stage -Recurse -Force | Where-Object {
        $_.Name -in @('.git', '.idea', '.trae') -or $_.Name -like '*.iml'
    } | Remove-Item -Recurse -Force

    $sourceZip = Join-Path $dist $sourceZipName
    New-ZipFromDirectory -SourceDir $stage -DestinationZip $sourceZip

    # 3) 源码包结构自检
    $zip = [System.IO.Compression.ZipFile]::OpenRead($sourceZip)
    try {
        $entries = @($zip.Entries | ForEach-Object { $_.FullName -replace '\\', '/' })
        $required = @('pom.xml', 'README.md', 'minispring-core/', 'demo-venue/', 'demo-library/', 'minispring-tests/')
        $missing = @()
        foreach ($req in $required) {
            if (-not ($entries | Where-Object { $_ -like "$req*" })) {
                $missing += $req
            }
        }
        if ($missing.Count -gt 0) {
            Write-Host ("[FAIL] 源码包缺少: " + ($missing -join ', ')) -ForegroundColor Red
            exit 1
        }
        $junk = @($entries | Where-Object { $_ -match '(^|/)(target|\.git|\.idea|\.trae)/' })
        if ($junk.Count -gt 0) {
            Write-Host ("[FAIL] 源码包包含应排除的文件: " + $junk[0]) -ForegroundColor Red
            exit 1
        }
        Write-Host "[OK] 源码包结构自检通过（根目录为 pom.xml、README.md 与四个模块，无外套目录）"
    } finally {
        $zip.Dispose()
    }

    # 4) 外层提交包：仅当设计文档存在时生成，不伪造空文档
    $docPath = Join-Path $root $DesignDoc
    if (-not (Test-Path $docPath)) {
        Write-Host ''
        Write-Host ("[提示] 未找到设计文档 '{0}'，已生成源码包，跳过外层提交包。" -f $DesignDoc) -ForegroundColor Yellow
        Write-Host ("       将 DOCX 放到项目根目录后重新运行，即可生成 {0}_MiniSpring.zip。" -f $GroupName)
        Write-Host ("源码包: {0}" -f $sourceZip)
        exit 0
    }

    New-Item -ItemType Directory -Path $outerStage | Out-Null
    Copy-Item -Path $docPath -Destination (Join-Path $outerStage 'MiniSpring项目设计文档.docx')
    Copy-Item -Path $sourceZip -Destination (Join-Path $outerStage $sourceZipName)

    $outerZip = Join-Path $dist ("{0}_MiniSpring.zip" -f $GroupName)
    New-ZipFromDirectory -SourceDir $outerStage -DestinationZip $outerZip

    $outerCheck = [System.IO.Compression.ZipFile]::OpenRead($outerZip)
    try {
        $names = @($outerCheck.Entries | Where-Object { $_.FullName -notlike '*/' })
        if ($names.Count -ne 2) {
            Write-Host ("[FAIL] 外层包应恰好包含 2 个文件，实际 {0} 个" -f $names.Count) -ForegroundColor Red
            exit 1
        }
        Write-Host "[OK] 外层包结构自检通过（恰好 2 个文件）"
    } finally {
        $outerCheck.Dispose()
    }

    Write-Host ''
    Write-Host ("源码包: {0}" -f $sourceZip)
    Write-Host ("提交包: {0}" -f $outerZip)
} finally {
    Remove-Item -Path $stage, $outerStage -Recurse -Force -ErrorAction SilentlyContinue
    Pop-Location
}