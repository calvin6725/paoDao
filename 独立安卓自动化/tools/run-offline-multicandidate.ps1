param([Parameter(Mandatory=$true)][string]$Config)
$ErrorActionPreference = 'Stop'
$buildDir = Join-Path ([IO.Path]::GetTempPath()) ('paodao-multicandidate-' + [guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Path $buildDir | Out-Null
    $root = Split-Path -Parent $PSScriptRoot
    $packageDir = Join-Path $root 'app/src/main/java/com/paodao/safeprobe'
    $names = @('LandmarkCorrelation.java','SceneColorDistribution.java','OfflineAuditSession.java','RecognitionAudit.java','OfflineSceneScanner.java',
               'SceneDecision.java','TemplateMatcher.java')
    $sources = @($names | ForEach-Object { Join-Path $packageDir $_ })
    $sources += Join-Path $PSScriptRoot 'OfflineLandmarkProbe.java'
    $sources += Join-Path $PSScriptRoot 'OfflineCommonShiftProbe.java'
    $sources += Join-Path $PSScriptRoot 'OfflineMultiCandidateProbe.java'
    & javac -encoding UTF-8 -d $buildDir @sources
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败。请检查 JDK 17 或更新版本。' }
    & java '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' -cp $buildDir com.paodao.safeprobe.OfflineMultiCandidateProbe $Config
    $result = $LASTEXITCODE
} finally {
    if (Test-Path -LiteralPath $buildDir) { Remove-Item -LiteralPath $buildDir -Recurse -Force }
}
exit $result
