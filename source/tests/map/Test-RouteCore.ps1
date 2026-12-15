param(
    [string]$JdkRoot='C:\Program Files\Java\jdk-17',
    [string]$BuildDirectory=(Join-Path $PSScriptRoot '../../.test-build/map-core')
)
$ErrorActionPreference='Stop'
New-Item -ItemType Directory -Path $BuildDirectory -Force | Out-Null
$core=Join-Path $PSScriptRoot '../../java/vn/tx8/map/core'
$sources=@(Get-ChildItem -LiteralPath $core -Filter '*.java' | Select-Object -ExpandProperty FullName)+@((Join-Path $PSScriptRoot 'RouteCoreTest.java'))
& (Join-Path $JdkRoot 'bin/javac.exe') -encoding UTF-8 -source 8 -target 8 -Xlint:-options -d $BuildDirectory $sources
if($LASTEXITCODE -ne 0){throw 'Route core compilation failed'}
& (Join-Path $JdkRoot 'bin/java.exe') -cp $BuildDirectory RouteCoreTest
if($LASTEXITCODE -ne 0){throw 'Route core checks failed'}
