param([Parameter(Mandatory=$true)][string]$Inventory, [Parameter(Mandatory=$true)][string]$Split, [string]$Usage)
$ErrorActionPreference = 'Stop'
$buildDir = Join-Path ([IO.Path]::GetTempPath()) ('paodao-split-check-' + [guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Path $buildDir | Out-Null
    $sources = @((Join-Path $PSScriptRoot 'OfflineSampleInventory.java'), (Join-Path $PSScriptRoot 'OfflineSplitCheck.java'))
    & javac -encoding UTF-8 -d $buildDir @sources
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败。请检查 JDK 17 或更新版本。' }
    $toolArgs = @($Inventory, $Split)
    if ($PSBoundParameters.ContainsKey('Usage')) { $toolArgs += $Usage }
    & java '-Dfile.encoding=UTF-8' -cp $buildDir com.paodao.safeprobe.OfflineSplitCheck @toolArgs
    $result = $LASTEXITCODE
} finally {
    if (Test-Path -LiteralPath $buildDir) { Remove-Item -LiteralPath $buildDir -Recurse -Force }
}
exit $result
