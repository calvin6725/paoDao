param([Parameter(Mandatory=$true)][string]$Config)
$ErrorActionPreference = 'Stop'
$buildDir = Join-Path ([IO.Path]::GetTempPath()) ('paodao-color-matrix-' + [guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Path $buildDir | Out-Null
    $packageDir = Join-Path (Split-Path -Parent $PSScriptRoot) 'app/src/main/java/com/paodao/safeprobe'
    $sources = @('LandmarkCorrelation.java','SceneColorDistribution.java','SceneColorGrid.java') | ForEach-Object { Join-Path $packageDir $_ }
    $sources += Join-Path $PSScriptRoot 'OfflineLandmarkProbe.java'
    $sources += Join-Path $PSScriptRoot 'OfflineSampleInventory.java'
    $sources += Join-Path $PSScriptRoot 'OfflineColorGridMatrix.java'
    & javac -encoding UTF-8 -d $buildDir @sources
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败。请检查 JDK 17 或更新版本。' }
    & java '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' -cp $buildDir com.paodao.safeprobe.OfflineColorGridMatrix $Config
    $result = $LASTEXITCODE
} finally {
    if (Test-Path -LiteralPath $buildDir) { Remove-Item -LiteralPath $buildDir -Recurse -Force }
}
exit $result
