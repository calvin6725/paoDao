param(
    [Parameter(Mandatory=$true)][string]$Source, [Parameter(Mandatory=$true)][string]$Target,
    [Parameter(Mandatory=$true)][int]$Left1, [Parameter(Mandatory=$true)][int]$Top1,
    [Parameter(Mandatory=$true)][int]$Right1, [Parameter(Mandatory=$true)][int]$Bottom1,
    [Parameter(Mandatory=$true)][int]$Left2, [Parameter(Mandatory=$true)][int]$Top2,
    [Parameter(Mandatory=$true)][int]$Right2, [Parameter(Mandatory=$true)][int]$Bottom2,
    [Parameter(Mandatory=$true)][int]$Radius, [Parameter(Mandatory=$true)][int]$Step
)
$ErrorActionPreference = 'Stop'
$buildDir = Join-Path ([IO.Path]::GetTempPath()) ('paodao-common-shift-' + [guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Path $buildDir | Out-Null
    $root = Split-Path -Parent $PSScriptRoot
    $packageDir = Join-Path $root 'app/src/main/java/com/paodao/safeprobe'
    $names = @('LandmarkCorrelation.java','OfflineAuditSession.java','RecognitionAudit.java','OfflineSceneScanner.java',
               'SceneDecision.java','TemplateMatcher.java')
    $sources = @($names | ForEach-Object { Join-Path $packageDir $_ })
    $sources += Join-Path $PSScriptRoot 'OfflineLandmarkProbe.java'
    $sources += Join-Path $PSScriptRoot 'OfflineCommonShiftProbe.java'
    & javac -encoding UTF-8 -d $buildDir @sources
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败。请检查 JDK 17 或更新版本。' }
    & java '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' -cp $buildDir com.paodao.safeprobe.OfflineCommonShiftProbe $Source $Target $Left1 $Top1 $Right1 $Bottom1 $Left2 $Top2 $Right2 $Bottom2 $Radius $Step
    $result = $LASTEXITCODE
} finally {
    if (Test-Path -LiteralPath $buildDir) { Remove-Item -LiteralPath $buildDir -Recurse -Force }
}
exit $result
