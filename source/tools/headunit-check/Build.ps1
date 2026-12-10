param(
    [Parameter(Mandatory=$true)][string]$SdkRoot,
    [string]$JdkRoot = 'C:\Program Files\Java\jdk-17',
    [Parameter(Mandatory=$true)][string]$SigningKey,
    [Parameter(Mandatory=$true)][string]$OutputApk,
    [string]$BuildDirectory = (Join-Path $PSScriptRoot '.build')
)
$ErrorActionPreference = 'Stop'
$buildRoot = [IO.Path]::GetFullPath($BuildDirectory).TrimEnd('\')
$toolRoot = Join-Path $SdkRoot 'build-tools\34.0.0'
$androidJar = Join-Path $SdkRoot 'platforms\android-34\android.jar'
$env:JAVA_HOME = $JdkRoot
function Run([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Build failed: $Program ($LASTEXITCODE)" }
}
if (!(Test-Path -LiteralPath $SigningKey)) { throw 'Signing key not found.' }
foreach ($name in @('classes','dex')) {
    $target = [IO.Path]::GetFullPath((Join-Path $buildRoot $name))
    if (!$target.StartsWith($buildRoot+'\',[StringComparison]::OrdinalIgnoreCase)) { throw 'Build path outside build directory.' }
    if (Test-Path -LiteralPath $target) { Remove-Item -LiteralPath $target -Recurse -Force }
    New-Item -ItemType Directory -Path $target -Force | Out-Null
}
Run (Join-Path $toolRoot 'aapt2.exe') @('link','-o',(Join-Path $buildRoot 'unsigned.apk'),'-I',$androidJar,'--manifest',(Join-Path $PSScriptRoot 'AndroidManifest.xml'))
$files = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'java') -Filter '*.java' -Recurse | Select-Object -ExpandProperty FullName)
Run (Join-Path $JdkRoot 'bin\javac.exe') (@('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-classpath',$androidJar,'-d',(Join-Path $buildRoot 'classes')) + $files)
Run (Join-Path $JdkRoot 'bin\jar.exe') @('cf',(Join-Path $buildRoot 'classes.jar'),'-C',(Join-Path $buildRoot 'classes'),'.')
Run (Join-Path $toolRoot 'd8.bat') @('--lib',$androidJar,'--min-api','26','--output',(Join-Path $buildRoot 'dex'),(Join-Path $buildRoot 'classes.jar'))
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::Open((Join-Path $buildRoot 'unsigned.apk'),[IO.Compression.ZipArchiveMode]::Update)
try { [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,(Join-Path $buildRoot 'dex\classes.dex'),'classes.dex') | Out-Null } finally { $archive.Dispose() }
Run (Join-Path $toolRoot 'zipalign.exe') @('-f','4',(Join-Path $buildRoot 'unsigned.apk'),(Join-Path $buildRoot 'aligned.apk'))
New-Item -ItemType Directory -Path (Split-Path ([IO.Path]::GetFullPath($OutputApk)) -Parent) -Force | Out-Null
Run (Join-Path $toolRoot 'apksigner.bat') @('sign','--ks',$SigningKey,'--ks-key-alias','androiddebugkey','--ks-pass','pass:android','--key-pass','pass:android','--v4-signing-enabled','false','--out',$OutputApk,(Join-Path $buildRoot 'aligned.apk'))
Run (Join-Path $toolRoot 'apksigner.bat') @('verify','--verbose',$OutputApk)
Get-FileHash -LiteralPath $OutputApk -Algorithm SHA256
