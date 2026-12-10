[CmdletBinding()]
param(
    [string]$DatasetPath = '',
    [string]$OutputDirectory = '',
    [ValidateRange(1, 8)][int]$TopK = 5,
    [ValidateRange(300, 1200)][int]$ChunkSize = 900,
    [ValidateRange(0, 200)][int]$ChunkOverlap = 100,
    [string]$CompareWith = '',
    [switch]$Verify
)
$ErrorActionPreference = 'Stop'
$taskRepo = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
if (!$DatasetPath) { $DatasetPath = Join-Path $taskRepo 'evaluation/rag/dataset.json' }
if (!$OutputDirectory) { $OutputDirectory = Join-Path $taskRepo 'backend/target/rag-evaluation' }
$taskDataset = (Resolve-Path -LiteralPath $DatasetPath).Path
$taskOutput = [System.IO.Path]::GetFullPath($OutputDirectory)
if (Test-Path -LiteralPath $taskOutput -PathType Leaf) { throw '输出目录不能指向现有文件。' }
$taskArguments = @('-q', '-Dtest=RagEvaluationBenchmarkTest',
    "-Drag.eval.dataset=$taskDataset", "-Drag.eval.output=$taskOutput",
    "-Drag.eval.topK=$TopK", "-Drag.eval.chunkSize=$ChunkSize",
    "-Drag.eval.chunkOverlap=$ChunkOverlap")
if ($Verify) {
    if ($TopK -ne 5) { throw '召回回归门槛仅适用于 TopK=5。' }
    $taskArguments += '-Drag.eval.verify=true'
}
if ($CompareWith) {
    $taskBaseline = (Resolve-Path -LiteralPath $CompareWith).Path
    if ($taskBaseline -eq (Join-Path $taskOutput 'report.json')) { throw '对比报告不能被本次输出覆盖，请使用另一输出目录。' }
    $taskArguments += "-Drag.eval.compare=$taskBaseline"
}
Push-Location (Join-Path $taskRepo 'backend')
try {
    $taskArguments += 'test'
    & ./mvnw.cmd @taskArguments
    if ($LASTEXITCODE -ne 0) { throw '离线评测失败，请查看测试报告；已生成的评测报告仍可检查。' }
} finally { Pop-Location }
Write-Output ("评测完成：" + (Join-Path $taskOutput 'report.md'))
if ($CompareWith) { Write-Output ("配置对比：" + (Join-Path $taskOutput 'comparison.md')) }
