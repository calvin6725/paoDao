param(
    [Parameter(Mandatory=$true)][string]$Source,
    [Parameter(Mandatory=$true)][string]$Target,
    [Parameter(Mandatory=$true)][int]$Left,
    [Parameter(Mandatory=$true)][int]$Top,
    [Parameter(Mandatory=$true)][int]$Right,
    [Parameter(Mandatory=$true)][int]$Bottom,
    [ValidateRange(0,20)][int]$Radius = 4
)
$ErrorActionPreference = 'Stop'
$buildDir = Join-Path ([IO.Path]::GetTempPath()) ('paodao-landmark-' + [guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Path $buildDir | Out-Null
    $root = Split-Path -Parent $PSScriptRoot
    $core = Join-Path $root 'app/src/main/java/com/paodao/safeprobe/LandmarkCorrelation.java'
    & javac -encoding UTF-8 -d $buildDir $core (Join-Path $PSScriptRoot 'OfflineLandmarkProbe.java')
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败。请检查 JDK 17 或更新版本。' }
    & java '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' -cp $buildDir com.paodao.safeprobe.OfflineLandmarkProbe $Source $Target "$Left" "$Top" "$Right" "$Bottom" "$Radius"
    $result = $LASTEXITCODE
} finally {
    if (Test-Path -LiteralPath $buildDir) { Remove-Item -LiteralPath $buildDir -Recurse -Force }
}
exit $result
