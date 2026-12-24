[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][ValidateSet('vectors','rank','answer')][string]$Stage,
    [Parameter(Mandatory=$true)][ValidateNotNullOrEmpty()][string]$OutputDirectory,
    [ValidatePattern('^(dev|test|v1|v2)(,(dev|test|v1|v2))*$')][string]$Sets = 'dev,test,v1,v2'
)

$ErrorActionPreference = 'Stop'
$base = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputDirectory)
$phase = $Stage.ToLowerInvariant()
$names = $Sets.ToLowerInvariant().Split(',')
if (($names | Sort-Object -Unique | Measure-Object).Count -ne $names.Count) { throw 'Duplicate suite name.' }
foreach ($name in $names) {
    if ($phase -ne 'vectors' -and !(Test-Path -LiteralPath (Join-Path $base "$name-vectors.json"))) {
        throw "Missing $name vectors. Run vectors first."
    }
    if ($phase -eq 'answer' -and !(Test-Path -LiteralPath (Join-Path $base "ranking/$name.json"))) {
        throw "Missing $name rankings. Run rank first."
    }
    $target = if ($phase -eq 'answer') { "answers/$name.json" } else { "ranking/$name.json" }
    if ($phase -ne 'vectors' -and (Test-Path -LiteralPath (Join-Path $base $target))) {
        throw "Existing output $target. Use a fresh output directory or select remaining suites."
    }
}
& node.exe (Join-Path $PSScriptRoot 'check-verified.mjs') --labels-only
if ($LASTEXITCODE -ne 0) { throw 'Dataset check failed.' }
Push-Location (Join-Path $PSScriptRoot '../../backend')
try {
    & .\mvnw.cmd -B -ntp -Dtest=RagPairedBenchmarkTest '-Drag.paired=true' "-Drag.paired.phase=$phase" "-Drag.paired.sets=$($names -join ',')" "-Drag.paired.out=$base" test
    if ($LASTEXITCODE -ne 0) { throw "Benchmark $phase failed." }
} finally {
    Pop-Location
}
