param([Parameter(Mandatory=$true)][string]$Source, [Parameter(Mandatory=$true)][string]$Target,
      [Parameter(Mandatory=$true)][int]$Left, [Parameter(Mandatory=$true)][int]$Top,
      [Parameter(Mandatory=$true)][int]$Right, [Parameter(Mandatory=$true)][int]$Bottom,
      [int]$Step=4)
$ErrorActionPreference = 'Stop'
$buildDir = Join-Path ([IO.Path]::GetTempPath()) ('paodao-gradient-' + [guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Path $buildDir | Out-Null
    $packageDir = Join-Path (Split-Path -Parent $PSScriptRoot) 'app/src/main/java/com/paodao/safeprobe'
    $sources = @('LandmarkCorrelation.java','SceneGradientGrid.java') | ForEach-Object { Join-Path $packageDir $_ }
    $sources += Join-Path $PSScriptRoot 'OfflineLandmarkProbe.java'
    $sources += Join-Path $PSScriptRoot 'OfflineGradientProbe.java'
    & javac -encoding UTF-8 -d $buildDir @sources
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败。请检查 JDK 17 或更新版本。' }
    & java '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' -cp $buildDir com.paodao.safeprobe.OfflineGradientProbe $Source $Target $Left $Top $Right $Bottom $Step
    $result = $LASTEXITCODE
} finally {
    if (Test-Path -LiteralPath $buildDir) { Remove-Item -LiteralPath $buildDir -Recurse -Force }
}
exit $result
