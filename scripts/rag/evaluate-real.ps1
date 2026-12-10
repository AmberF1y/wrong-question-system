[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][ValidateSet('development','holdout')][string]$Split,
    [Parameter(Mandatory=$true)][ValidatePattern('^[A-Za-z0-9_-]+$')][string]$Label,
    [Parameter(Mandatory=$true)][string]$VectorsPath,
    [Parameter(Mandatory=$true)][string]$OutputDirectory,
    [string]$EmbeddingUrl = 'http://127.0.0.1:18141/v1',
    [string]$ChatUrl = 'http://127.0.0.1:18143/v1',
    [string]$EmbeddingModel = 'qwen3-embedding-0.6b',
    [string]$ChatModel = 'qwen2.5-3b-instruct',
    [string]$EmbeddingArtifact = 'sha256:06507c7b42688469c4e7298b0a1e16deff06caf291cf0a5b278c308249c3e439',
    [string]$ChatArtifact = 'sha256:626b4a6678b86442240e33df819e00132d3ba7dddfe1cdc4fbb18e0a9615c62d',
    [string]$Runtime = 'llama.cpp-b7501-vulkan-emb-cuda-chat-temp0-seed42-json-object',
    [switch]$EvidenceGate,
    [switch]$RetrievalOnly,
    [switch]$ReuseVectors
)
$ErrorActionPreference = 'Stop'
$evalRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$evalOutput = [IO.Path]::GetFullPath($OutputDirectory)
$evalVectors = [IO.Path]::GetFullPath($VectorsPath)
$evalCorpus = Join-Path $evalRoot 'evaluation/rag/dataset.json'
$evalQuestions = Join-Path $evalRoot 'evaluation/rag/real/queries-v1.json'
$evalReport = Join-Path $evalOutput ($Split + '.json')
foreach ($evalValue in $EmbeddingModel,$ChatModel,$EmbeddingArtifact,$ChatArtifact,$Runtime) {
    if ($evalValue -notmatch '^[A-Za-z0-9:._ /-]+$') { throw 'Invalid model or run identifier.' }
}
foreach ($evalUrl in $EmbeddingUrl,$ChatUrl) {
    if ($evalUrl -notmatch '^https?://[A-Za-z0-9.\[\]:/_-]+/?$') { throw 'Invalid model API URL.' }
}
if (Test-Path -LiteralPath $evalReport) {
    throw "Output exists. Use another report directory: $evalReport"
}
if ([string]::Equals($evalReport, $evalVectors, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'The report and the vector cache must be different files.'
}
if ($ReuseVectors -and !(Test-Path -LiteralPath $evalVectors -PathType Leaf)) {
    throw "Vector cache is missing: $evalVectors"
}
$evalGenerate = if ($RetrievalOnly) { 'false' } else { 'true' }
$evalReuse = if ($ReuseVectors) { 'true' } else { 'false' }
$evalGate = if ($EvidenceGate) { 'true' } else { 'false' }
$evalArgs = @(
    '-q', '-Dtest=RagRealModelBenchmarkTest', '-Drag.real.eval=true',
    "-Drag.real.corpus=$evalCorpus", "-Drag.real.queries=$evalQuestions",
    "-Drag.real.split=$Split", "-Drag.real.label=$Label",
    "-Drag.real.vectors=$evalVectors", "-Drag.real.output=$evalOutput",
    "-Drag.real.embeddingUrl=$EmbeddingUrl", "-Drag.real.chatUrl=$ChatUrl",
    "-Drag.real.embeddingModel=$EmbeddingModel", "-Drag.real.chatModel=$ChatModel",
    "-Drag.real.embeddingArtifact=$EmbeddingArtifact", "-Drag.real.chatArtifact=$ChatArtifact",
    "-Drag.real.runtime=$Runtime", "-Drag.real.generate=$evalGenerate", "-Drag.real.reuse=$evalReuse",
    "-Drag.real.evidenceGate=$evalGate",
    'test'
)
Push-Location (Join-Path $evalRoot 'backend')
try {
    & .\mvnw.cmd @evalArgs
    if ($LASTEXITCODE -ne 0) { throw 'RAG evaluation failed. Check the Maven test output.' }
} finally { Pop-Location }
Get-Item -LiteralPath $evalReport | Select-Object -ExpandProperty FullName
