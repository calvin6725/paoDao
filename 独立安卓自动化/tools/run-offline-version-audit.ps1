param(
    [Parameter(Mandatory=$true)][string]$Manifest,
    [Parameter(Mandatory=$true)][string]$ImageDirectory
)
$ErrorActionPreference = 'Stop'
$dir = Join-Path ([System.IO.Path]::GetTempPath()) ('paodao-version-' + [guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Path $dir | Out-Null
    & javac -encoding UTF-8 -d $dir (Join-Path $PSScriptRoot 'OfflineSampleVersionAudit.java')
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败，请检查 JDK 17。' }
    & java -Dfile.encoding=UTF-8 -cp $dir com.paodao.safeprobe.OfflineSampleVersionAudit $Manifest $ImageDirectory
    $code = $LASTEXITCODE
} finally { Remove-Item -LiteralPath $dir -Recurse -Force -ErrorAction SilentlyContinue }
exit $code
