param([Parameter(Mandatory=$true)][string]$Source,[Parameter(Mandatory=$true)][string]$Target,
      [Parameter(Mandatory=$true)][int]$CenterX,[Parameter(Mandatory=$true)][int]$CenterY,
      [Parameter(Mandatory=$true)][int]$InnerRadius,[Parameter(Mandatory=$true)][int]$OuterRadius,
      [int]$Step=2,[int]$SearchRadius=4)
$ErrorActionPreference='Stop'
$dir=Join-Path ([IO.Path]::GetTempPath()) ('paodao-annular-'+[guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Path $dir | Out-Null
    $pkg=Join-Path (Split-Path -Parent $PSScriptRoot) 'app/src/main/java/com/paodao/safeprobe'
    $sources=@((Join-Path $pkg 'LandmarkCorrelation.java'),(Join-Path $pkg 'AnnularCorrelation.java'),(Join-Path $PSScriptRoot 'OfflineLandmarkProbe.java'),(Join-Path $PSScriptRoot 'OfflineAnnularProbe.java'))
    & javac -encoding UTF-8 -d $dir @sources
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败，请检查 JDK 17。' }
    & java '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' -cp $dir com.paodao.safeprobe.OfflineAnnularProbe $Source $Target $CenterX $CenterY $InnerRadius $OuterRadius $Step $SearchRadius
    $code=$LASTEXITCODE
} finally { if (Test-Path -LiteralPath $dir) { Remove-Item -LiteralPath $dir -Recurse -Force } }
exit $code
