param([Parameter(Mandatory=$true)][string]$Serial,[string]$SdkRoot=(Join-Path $env:LOCALAPPDATA 'Android\Sdk'),[string]$JdkRoot='C:\Program Files\Java\jdk-17',[string]$BuildDirectory=(Join-Path $PSScriptRoot '.binder-test-build'))
$ErrorActionPreference='Stop'
$env:JAVA_HOME=$JdkRoot
function Checked([string]$Program,[string[]]$Arguments){& $Program @Arguments;if($LASTEXITCODE -ne 0){throw "Test step failed: $Program"}}
$root=Split-Path $PSScriptRoot -Parent
$classes=Join-Path $BuildDirectory ('classes-'+[guid]::NewGuid().ToString('N'))
$dex=Join-Path $BuildDirectory ('dex-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes,$dex -Force | Out-Null
$androidJar=Join-Path $SdkRoot 'platforms\android-34\android.jar'
$sources=@((Join-Path $root 'java\vn\tx8\vehicle\CanWire.java'),(Join-Path $root 'java\vn\tx8\vehicle\core\MgHsCanProfile.java'),(Join-Path $root 'java\vn\tx8\vehicle\core\Metric.java'),(Join-Path $root 'java\vn\tx8\vehicle\core\ClimateAction.java'),(Join-Path $root 'java\vn\tx8\vehicle\core\TelemetryStore.java'),(Join-Path $PSScriptRoot 'android\CanWireTest.java'))
Checked (Join-Path $JdkRoot 'bin\javac.exe') (@('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-classpath',$androidJar,'-d',$classes)+$sources)
$jar=Join-Path $BuildDirectory 'binder-tests.jar'
Checked (Join-Path $JdkRoot 'bin\jar.exe') @('cf',$jar,'-C',$classes,'.')
Checked (Join-Path $SdkRoot 'build-tools\34.0.0\d8.bat') @('--lib',$androidJar,'--min-api','26','--output',$dex,$jar)
$runtime=Join-Path $BuildDirectory 'binder-tests-runtime.jar'
Checked (Join-Path $JdkRoot 'bin\jar.exe') @('cf',$runtime,'-C',$dex,'classes.dex')
$adb=Join-Path $SdkRoot 'platform-tools\adb.exe'
Checked $adb @('-s',$Serial,'push',$runtime,'/data/local/tmp/mg-can-contract-tests.jar')
Checked $adb @('-s',$Serial,'shell','CLASSPATH=/data/local/tmp/mg-can-contract-tests.jar app_process / vn.tx8.vehicle.tests.CanWireTest')
