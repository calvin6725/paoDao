param([Parameter(Mandatory=$true)][string[]]$Reference,
      [Parameter(Mandatory=$true)][string[]]$Target)
$ErrorActionPreference='Stop'
$dir=Join-Path ([IO.Path]::GetTempPath()) ('paodao-annular-batch-'+[guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Path $dir | Out-Null
    $pkg=Join-Path (Split-Path -Parent $PSScriptRoot) 'app/src/main/java/com/paodao/safeprobe'
    $sources=@('LandmarkCorrelation.java','AnnularCorrelation.java','OfflineAuditSession.java','RecognitionAudit.java','OfflineSceneScanner.java','TemplateMatcher.java','SceneDecision.java','AnnularMapReference.java','AnnularCandidateComparison.java') | ForEach-Object { Join-Path $pkg $_ }
    $sources+=@((Join-Path $PSScriptRoot 'OfflineLandmarkProbe.java'),(Join-Path $PSScriptRoot 'OfflineAnnularBatch.java'))
    & javac -encoding UTF-8 -d $dir @sources
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败，请检查 JDK 17。' }
    & java '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' -cp $dir com.paodao.safeprobe.OfflineAnnularBatch @Reference '--' @Target
    $code=$LASTEXITCODE
} finally { if (Test-Path -LiteralPath $dir) { Remove-Item -LiteralPath $dir -Recurse -Force } }
exit $code
