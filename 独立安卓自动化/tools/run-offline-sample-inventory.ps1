param([Parameter(Mandatory=$true)][string]$Config)
$ErrorActionPreference = 'Stop'
$buildDir = Join-Path ([IO.Path]::GetTempPath()) ('paodao-sample-inventory-' + [guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Path $buildDir | Out-Null
    $source = Join-Path $PSScriptRoot 'OfflineSampleInventory.java'
    & javac -encoding UTF-8 -d $buildDir $source
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败。请检查 JDK 17 或更新版本。' }
    & java '-Dfile.encoding=UTF-8' -cp $buildDir com.paodao.safeprobe.OfflineSampleInventory $Config
    $result = $LASTEXITCODE
} finally {
    if (Test-Path -LiteralPath $buildDir) { Remove-Item -LiteralPath $buildDir -Recurse -Force }
}
exit $result
