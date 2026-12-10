param([string]$JdkRoot='C:\Program Files\Java\jdk-17',[string]$BuildDirectory=(Join-Path $PSScriptRoot '..\.test-build\wyn'))
$ErrorActionPreference='Stop'
New-Item -ItemType Directory -Path $BuildDirectory -Force | Out-Null
$root=Split-Path $PSScriptRoot -Parent
$sources=@('WynReading.java','WynStore.java','WynUiParser.java') | ForEach-Object {Join-Path $root ('java\vn\tx8\wyn\'+$_)}
$sources+=Join-Path $PSScriptRoot 'java\vn\tx8\wyn\WynCoreTest.java'
& (Join-Path $JdkRoot 'bin\javac.exe') -encoding UTF-8 -source 8 -target 8 -Xlint:-options -d $BuildDirectory @sources
if($LASTEXITCODE -ne 0){throw 'WYN core test compilation failed'}
& (Join-Path $JdkRoot 'bin\java.exe') -cp $BuildDirectory vn.tx8.wyn.WynCoreTest
if($LASTEXITCODE -ne 0){throw 'WYN core tests failed'}
