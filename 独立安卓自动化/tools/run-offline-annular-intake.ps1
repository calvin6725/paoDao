param([Parameter(Mandatory=$true)][string[]]$Image)
$ErrorActionPreference='Stop'
$dir=Join-Path ([IO.Path]::GetTempPath()) ('paodao-annular-intake-'+[guid]::NewGuid().ToString('N'))
try {
    New-Item -ItemType Directory -Path $dir | Out-Null
    & javac -encoding UTF-8 -d $dir (Join-Path $PSScriptRoot 'OfflineAnnularIntake.java')
    if ($LASTEXITCODE -ne 0) { throw 'Java 编译失败，请检查 JDK 17。' }
    & java '-Djava.awt.headless=true' '-Dfile.encoding=UTF-8' -cp $dir com.paodao.safeprobe.OfflineAnnularIntake @Image
    $code=$LASTEXITCODE
} finally { if (Test-Path -LiteralPath $dir) { Remove-Item -LiteralPath $dir -Recurse -Force } }
exit $code
