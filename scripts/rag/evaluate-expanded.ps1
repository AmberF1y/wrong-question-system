[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][ValidateSet('Vectors','Compare')][string]$Stage,
    [Parameter(Mandatory=$true)][string]$OutputDirectory,
    [switch]$IncludeLegacy
)

# Local servers only. Each stage writes to the same experiment directory.
$ErrorActionPreference = 'Stop'
$base = [IO.Path]::GetFullPath($OutputDirectory)
$evaluator = Join-Path $PSScriptRoot 'evaluate-real.ps1'
$checker = Join-Path $PSScriptRoot 'check-expanded.mjs'
$common = @{
    Compact = $true
    MaxAnswerTokens = 256
    Runtime = 'llama.cpp-b7501-vulkan-emb-rank-cuda-chat-temp0-seed42-json-cache0'
}
$parts = @('development', 'holdout')
if ($IncludeLegacy) { $parts += 'legacy' }

& node.exe $checker --labels-only
if ($LASTEXITCODE -ne 0) { throw 'Invalid dataset or labels.' }
foreach ($part in $parts) {
    $legacy = $part -eq 'legacy'
    $common.Dataset = if ($legacy) { 'original' } else { 'expanded' }
    $common.Split = if ($legacy) { 'holdout' } else { $part }
    $common.VectorsPath = Join-Path $base "$part-vectors.json"
    if ($Stage -eq 'Vectors') {
        & $evaluator @common -Label cache -RetrievalOnly -EvidenceGate -OutputDirectory (Join-Path $base "prep/$part")
        continue
    }
    if ($legacy) {
        & $evaluator @common -Label legacy -ReuseVectors -EvidenceGate -Rerank -GroundedAnswer -OutputDirectory (Join-Path $base 'legacy')
        continue
    }
    & $evaluator @common -Label gate -ReuseVectors -EvidenceGate -OutputDirectory (Join-Path $base 'gate')
    & $evaluator @common -Label rerank-grounded -ReuseVectors -EvidenceGate -Rerank -GroundedAnswer -OutputDirectory (Join-Path $base 'rerank-grounded')
    if ($part -eq 'holdout') {
        & $evaluator @common -Label hybrid -ReuseVectors -RetrievalOnly -OutputDirectory (Join-Path $base 'hybrid')
        & $evaluator @common -Label rerank -ReuseVectors -EvidenceGate -Rerank -OutputDirectory (Join-Path $base 'rerank')
    }
}
if ($Stage -eq 'Compare') {
    & node.exe $checker $base
    if ($LASTEXITCODE -ne 0) { throw 'Comparison verification failed.' }
}
