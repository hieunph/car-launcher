param(
    [Parameter(Mandatory=$true)][string]$Serial,
    [Parameter(Mandatory=$true)][string]$SdkRoot,
    [string]$JdkRoot='C:\Program Files\Java\jdk-17',
    [string]$SourceRoot='E:/car-launcher/source',
    [Parameter(Mandatory=$true)][string]$BuildDirectory,
    [Parameter(Mandatory=$true)][string]$MapLibreClasses,
    [ValidateSet('base','journey','poi','detour')][string]$Mode='base'
)
$ErrorActionPreference='Stop'
if($Serial -ne 'emulator-5582'){throw 'This fixture is restricted to the hidden test emulator.'}
$env:JAVA_HOME=$JdkRoot
function Checked([string]$Program,[string[]]$Arguments){& $Program @Arguments;if($LASTEXITCODE -ne 0){throw "Map test failed: $Program"}}
$tools=Join-Path $SdkRoot 'build-tools/35.0.0';$android=Join-Path $SdkRoot 'platforms/android-35/android.jar'
$target=Join-Path $SourceRoot '.build/classes.jar';$classes=Join-Path $BuildDirectory ('classes-'+[guid]::NewGuid().ToString('N'));$dex=Join-Path $BuildDirectory ('dex-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes,$dex -Force | Out-Null
$runner=if($Mode -eq 'journey'){'JourneyInteractionTest'}elseif($Mode -eq 'poi'){'PoiInteractionTest'}elseif($Mode -eq 'detour'){'DetourInteractionTest'}else{'MapInteractionTest'}
$manifest=Join-Path $BuildDirectory 'AndroidManifest.xml'
@'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="vn.tx8.map.tests">
<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="29" />
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<instrumentation android:name="vn.tx8.tests.MapInteractionTest" android:targetPackage="vn.tx8.waze.preview" android:label="Native map checks" />
<application android:testOnly="true" android:label="Map tests" android:allowBackup="false" />
</manifest>
'@ | ForEach-Object {$_.Replace('MapInteractionTest',$runner)} | Set-Content -LiteralPath $manifest -Encoding utf8
$unsigned=Join-Path $BuildDirectory 'unsigned.apk'
Checked (Join-Path $tools 'aapt2.exe') @('link','-o',$unsigned,'-I',$android,'--manifest',$manifest,'-A',(Join-Path $PSScriptRoot 'fixtures'))
Checked (Join-Path $JdkRoot 'bin/javac.exe') @('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-classpath',($android+';'+$target+';'+$MapLibreClasses),'-d',$classes,(Join-Path $PSScriptRoot ($runner+'.java')))
$jar=Join-Path $BuildDirectory 'tests.jar';Checked (Join-Path $JdkRoot 'bin/jar.exe') @('cf',$jar,'-C',$classes,'.')
Checked (Join-Path $tools 'd8.bat') @('--lib',$android,'--classpath',$target,'--classpath',$MapLibreClasses,'--min-api','26','--output',$dex,$jar)
Add-Type -AssemblyName System.IO.Compression.FileSystem
$a=[IO.Compression.ZipFile]::Open($unsigned,[IO.Compression.ZipArchiveMode]::Update)
try{[IO.Compression.ZipFileExtensions]::CreateEntryFromFile($a,(Join-Path $dex 'classes.dex'),'classes.dex') | Out-Null}finally{$a.Dispose()}
$aligned=Join-Path $BuildDirectory 'aligned.apk';Checked (Join-Path $tools 'zipalign.exe') @('-f','4',$unsigned,$aligned)
$apk=Join-Path $BuildDirectory 'map-tests.apk';Checked (Join-Path $tools 'apksigner.bat') @('sign','--ks',(Join-Path $SourceRoot '.build/tx8-development.keystore'),'--ks-key-alias','androiddebugkey','--ks-pass','pass:android','--key-pass','pass:android','--out',$apk,$aligned)
$adb=Join-Path $SdkRoot 'platform-tools/adb.exe'
Checked $adb @('-s',$Serial,'install','-t','--no-incremental','-r',$apk)
# Preserve permissions granted by the person using the hidden lab.
$before=(& $adb -s $Serial shell dumpsys package vn.tx8.waze.preview) -join "`n"
$permissions=@('android.permission.ACCESS_FINE_LOCATION','android.permission.ACCESS_COARSE_LOCATION')
$granted=@{};foreach($p in $permissions){$granted[$p]=$before -match ([regex]::Escape($p)+': granted=true');& $adb -s $Serial shell pm revoke vn.tx8.waze.preview $p}
try{
    $output=& $adb -s $Serial shell am instrument -w ("vn.tx8.map.tests/vn.tx8.tests."+$runner) 2>&1 | Out-String
    $output | Write-Output
    if($LASTEXITCODE -ne 0 -or $output -notmatch $(if($Mode -eq 'journey'){'JOURNEY_PASS'}elseif($Mode -eq 'poi'){'POI_PASS'}elseif($Mode -eq 'detour'){'DETOUR_PASS'}else{'MAP_PASS'})){throw 'Native map instrumentation failed'}
}finally{
    foreach($p in $permissions){if($granted[$p]){& $adb -s $Serial shell pm grant vn.tx8.waze.preview $p}else{& $adb -s $Serial shell pm revoke vn.tx8.waze.preview $p}}
}
