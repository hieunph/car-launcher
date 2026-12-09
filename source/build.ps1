param([string]$SdkRoot = (Join-Path $env:LOCALAPPDATA 'Android\Sdk'), [string]$JdkRoot = 'C:\Program Files\Java\jdk-17', [string]$BuildRoot = (Join-Path $PSScriptRoot '.build'))
$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
$deliveryRoot = Split-Path $projectRoot -Parent
$buildRoot = [IO.Path]::GetFullPath($BuildRoot)
$toolsRoot = Join-Path $SdkRoot 'build-tools\34.0.0'
$androidJar = Join-Path $SdkRoot 'platforms\android-34\android.jar'
$env:JAVA_HOME = $JdkRoot
function Invoke-Checked([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Build step failed ($LASTEXITCODE): $Program" }
}
$canonicalBuildRoot = [System.IO.Path]::GetFullPath($buildRoot).TrimEnd('\')
foreach ($generatedName in @('classes','dex')) {
    $generatedPath = [System.IO.Path]::GetFullPath((Join-Path $canonicalBuildRoot $generatedName))
    if (!(($generatedPath.StartsWith($canonicalBuildRoot + '\', [System.StringComparison]::OrdinalIgnoreCase))) -or (Split-Path $generatedPath -Leaf) -notin @('classes','dex')) { throw 'Refusing to clean a path outside the build directory.' }
    if (Test-Path -LiteralPath $generatedPath) { Remove-Item -LiteralPath $generatedPath -Recurse -Force }
}
New-Item -ItemType Directory -Path $buildRoot,(Join-Path $buildRoot 'classes'),(Join-Path $buildRoot 'dex') -Force | Out-Null
Invoke-Checked (Join-Path $toolsRoot 'aapt2.exe') @('compile','--dir',(Join-Path $projectRoot 'res'),'-o',(Join-Path $buildRoot 'resources.zip'))
Invoke-Checked (Join-Path $toolsRoot 'aapt2.exe') @('link','-o',(Join-Path $buildRoot 'unsigned.apk'),'-I',$androidJar,'--manifest',(Join-Path $projectRoot 'AndroidManifest.xml'),(Join-Path $buildRoot 'resources.zip'))
$sourceFiles = @(Get-ChildItem -LiteralPath (Join-Path $projectRoot 'java') -Filter '*.java' -Recurse | Select-Object -ExpandProperty FullName)
$javacArguments = @('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-classpath',$androidJar,'-d',(Join-Path $buildRoot 'classes')) + $sourceFiles
Invoke-Checked (Join-Path $JdkRoot 'bin\javac.exe') $javacArguments
Invoke-Checked (Join-Path $JdkRoot 'bin\jar.exe') @('cf',(Join-Path $buildRoot 'classes.jar'),'-C',(Join-Path $buildRoot 'classes'),'.')
Invoke-Checked (Join-Path $toolsRoot 'd8.bat') @('--lib',$androidJar,'--min-api','26','--output',(Join-Path $buildRoot 'dex'),(Join-Path $buildRoot 'classes.jar'))
Add-Type -AssemblyName System.IO.Compression.FileSystem
$apkArchive = [System.IO.Compression.ZipFile]::Open((Join-Path $buildRoot 'unsigned.apk'),[System.IO.Compression.ZipArchiveMode]::Update)
try { [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($apkArchive,(Join-Path $buildRoot 'dex\classes.dex'),'classes.dex') | Out-Null } finally { $apkArchive.Dispose() }
Invoke-Checked (Join-Path $toolsRoot 'zipalign.exe') @('-f','4',(Join-Path $buildRoot 'unsigned.apk'),(Join-Path $buildRoot 'aligned.apk'))
$keyPath = Join-Path $buildRoot 'tx8-development.keystore'
if (!(Test-Path -LiteralPath $keyPath)) {
    Invoke-Checked (Join-Path $JdkRoot 'bin\keytool.exe') @('-genkeypair','-keystore',$keyPath,'-alias','androiddebugkey','-storepass','android','-keypass','android','-keyalg','RSA','-keysize','2048','-validity','10000','-dname','CN=TX8 Home Development')
}
$apkPath = Join-Path $deliveryRoot 'MG-Home-v0.7.3.apk'
Invoke-Checked (Join-Path $toolsRoot 'apksigner.bat') @('sign','--ks',$keyPath,'--ks-key-alias','androiddebugkey','--ks-pass','pass:android','--key-pass','pass:android','--out',$apkPath,(Join-Path $buildRoot 'aligned.apk'))
Invoke-Checked (Join-Path $toolsRoot 'apksigner.bat') @('verify','--verbose',$apkPath)
Write-Output "APK ready: $apkPath"
