param(
    [Parameter(Mandatory=$true)][string]$Config,
    [ValidateRange(90,100)][int]$Threshold = 100
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$packageDir = Join-Path $root 'app/src/main/java/com/paodao/safeprobe'
$buildDir = Join-Path ([IO.Path]::GetTempPath()) ('paodao-offline-' + [guid]::NewGuid().ToString('N'))
$names = @('OfflineTemplateBank.java','OfflineAuditSession.java','RecognitionAudit.java','OfflineSceneScanner.java',
           'SceneDecision.java','TemplateMatcher.java','DiagnosticMatchConfig.java','ImageCrop.java')
try {
    New-Item -ItemType Directory -Path $buildDir | Out-Null
    $sources = @($names | ForEach-Object { Join-Path $packageDir $_ })
    $sources += Join-Path $PSScriptRoot 'OfflineSpawnCheck.java'
    & javac -encoding UTF-8 -d $buildDir @sources
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败。请检查 JDK 17 或更新版本。' }
    & java '-Dfile.encoding=UTF-8' -cp $buildDir com.paodao.safeprobe.OfflineSpawnCheck $Config "$Threshold"
    $result = $LASTEXITCODE
} finally {
    if (Test-Path -LiteralPath $buildDir) { Remove-Item -LiteralPath $buildDir -Recurse -Force }
}
exit $result
