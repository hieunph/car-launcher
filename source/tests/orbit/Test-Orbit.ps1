param(
    [Parameter(Mandatory=$true)][string]$Serial,
    [string]$SdkRoot=(Join-Path $env:LOCALAPPDATA 'Android\Sdk'),
    [string]$JdkRoot='C:\Program Files\Java\jdk-17',
    [string]$SourceRoot=(Join-Path $PSScriptRoot '..\..'),
    [string]$BuildDirectory=(Join-Path $PSScriptRoot '..\..\.test-build\orbit-interaction'),
    [ValidateSet('check','demo','protocol')][string]$Mode='check'
)
$ErrorActionPreference='Stop'
$env:JAVA_HOME=$JdkRoot
function Checked([string]$Program,[string[]]$Arguments){& $Program @Arguments;if($LASTEXITCODE -ne 0){throw "Orbit test step failed: $Program"}}
$tools=Join-Path $SdkRoot 'build-tools\34.0.0'
$android=Join-Path $SdkRoot 'platforms\android-34\android.jar'
$target=Join-Path $SourceRoot '.build\classes.jar'
$classes=Join-Path $BuildDirectory ('classes-'+[guid]::NewGuid().ToString('N'))
$dex=Join-Path $BuildDirectory ('dex-'+[guid]::NewGuid().ToString('N'))
$conversion=Join-Path $BuildDirectory ('pressure-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes,$dex,$conversion -Force | Out-Null
Checked (Join-Path $JdkRoot 'bin\javac.exe') @('-encoding','UTF-8','-d',$conversion,(Join-Path $SourceRoot 'java\vn\tx8\home\PressureUnit.java'),(Join-Path $PSScriptRoot 'PressureUnitTest.java'))
Checked (Join-Path $JdkRoot 'bin\java.exe') @('-cp',$conversion,'PressureUnitTest')
$unsigned=Join-Path $BuildDirectory 'unsigned.apk'
Checked (Join-Path $tools 'aapt2.exe') @('link','-o',$unsigned,'-I',$android,'--manifest',(Join-Path $PSScriptRoot 'AndroidManifest.xml'))
Checked (Join-Path $JdkRoot 'bin\javac.exe') @('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-classpath',($android+';'+$target),'-d',$classes,(Join-Path $PSScriptRoot 'OrbitInteractionTest.java'))
$jar=Join-Path $BuildDirectory 'tests.jar'
Checked (Join-Path $JdkRoot 'bin\jar.exe') @('cf',$jar,'-C',$classes,'.')
Checked (Join-Path $tools 'd8.bat') @('--lib',$android,'--classpath',$target,'--min-api','26','--output',$dex,$jar)
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive=[IO.Compression.ZipFile]::Open($unsigned,[IO.Compression.ZipArchiveMode]::Update)
try{[IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,(Join-Path $dex 'classes.dex'),'classes.dex') | Out-Null}finally{$archive.Dispose()}
$aligned=Join-Path $BuildDirectory 'aligned.apk'
Checked (Join-Path $tools 'zipalign.exe') @('-f','4',$unsigned,$aligned)
$apk=Join-Path $BuildDirectory 'orbit-tests.apk'
Checked (Join-Path $tools 'apksigner.bat') @('sign','--ks',(Join-Path $SourceRoot '.build\tx8-development.keystore'),'--ks-key-alias','androiddebugkey','--ks-pass','pass:android','--key-pass','pass:android','--out',$apk,$aligned)
$adb=Join-Path $SdkRoot 'platform-tools\adb.exe'
Checked $adb @('-s',$Serial,'install','-t','--no-incremental','-r',$apk)
$instrumentArgs=@('-s',$Serial,'shell','am','instrument','-w'); if($Mode -ne 'check'){$instrumentArgs+=@('-e','mode',$Mode)}; $instrumentArgs+='vn.tx8.orbit.tests/vn.tx8.tests.OrbitInteractionTest'
$output=& $adb @instrumentArgs 2>&1 | Out-String
$output | Write-Output
if($LASTEXITCODE -ne 0 -or $output -notmatch 'ORBIT_(DEMO_|PROTOCOL_)?PASS'){throw 'Android orbit interaction checks failed'}
