param([string]$JdkRoot='C:/Program Files/Java/jdk-17',[Parameter(Mandatory=$true)][string]$BuildDirectory)
$ErrorActionPreference='Stop'
New-Item -ItemType Directory -Path $BuildDirectory -Force | Out-Null
$core=Join-Path $PSScriptRoot '../../java/vn/tx8/map/core'
$sources=@(Get-ChildItem -LiteralPath $core -Filter '*.java'|Select-Object -ExpandProperty FullName)+@((Join-Path $PSScriptRoot 'DetourCoreTest.java'))
& (Join-Path $JdkRoot 'bin/javac.exe') -encoding UTF-8 -source 8 -target 8 -Xlint:-options -d $BuildDirectory $sources
if($LASTEXITCODE -ne 0){throw 'Detour core compile failed'}
& (Join-Path $JdkRoot 'bin/java.exe') -cp $BuildDirectory DetourCoreTest
if($LASTEXITCODE -ne 0){throw 'Detour core checks failed'}
