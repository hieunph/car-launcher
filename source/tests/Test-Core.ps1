param([string]$JdkRoot='C:\Program Files\Java\jdk-17',[string]$BuildDirectory=(Join-Path $PSScriptRoot '..\.test-build'))
$ErrorActionPreference='Stop'
New-Item -ItemType Directory -Path $BuildDirectory -Force | Out-Null
$sources=@(Get-ChildItem (Join-Path $PSScriptRoot '..\java\vn\tx8\vehicle\core') -Filter '*.java')+@(Get-ChildItem (Join-Path $PSScriptRoot 'java\vn\tx8\vehicle\core') -Filter '*.java')
& (Join-Path $JdkRoot 'bin\javac.exe') -encoding UTF-8 -source 8 -target 8 -Xlint:-options -d $BuildDirectory @($sources.FullName)
if($LASTEXITCODE -ne 0){throw 'Core test compilation failed'}
& (Join-Path $JdkRoot 'bin\java.exe') -cp $BuildDirectory vn.tx8.vehicle.core.VehicleCoreTest
if($LASTEXITCODE -ne 0){throw 'Core protocol tests failed'}
& (Join-Path $JdkRoot 'bin\java.exe') -cp $BuildDirectory vn.tx8.vehicle.core.VehicleReadoutTest
if($LASTEXITCODE -ne 0){throw 'Vehicle readout tests failed'}

& (Join-Path $JdkRoot 'bin\java.exe') -cp $BuildDirectory vn.tx8.vehicle.core.Tx8ProtocolTest
if($LASTEXITCODE -ne 0){throw 'TX8 profile tests failed'}
