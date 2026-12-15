param(
    [string]$SdkRoot = (Join-Path $env:LOCALAPPDATA 'Android\Sdk'),
    [string]$JdkRoot = 'C:\Program Files\Java\jdk-17',
    [string]$BuildRoot = (Join-Path $PSScriptRoot '.build')
)
$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = $JdkRoot
$env:ANDROID_HOME = [IO.Path]::GetFullPath($SdkRoot)
if (!(Test-Path (Join-Path $env:ANDROID_HOME 'platforms/android-35/android.jar'))) { throw 'Install Android SDK platform 35 and build-tools 35.0.0 first.' }
# Keep the original signing identity: replacement APKs must update installed MG Home.
$keyPath = Join-Path $PSScriptRoot '.build/tx8-development.keystore'
if (!(Test-Path -LiteralPath $keyPath)) {
    New-Item -ItemType Directory -Path (Split-Path $keyPath -Parent) -Force | Out-Null
    & (Join-Path $JdkRoot 'bin/keytool.exe') -genkeypair -keystore $keyPath -alias androiddebugkey -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=TX8 Home Development'
    if ($LASTEXITCODE -ne 0) { throw 'Cannot create development signing key' }
}
& (Join-Path $PSScriptRoot 'gradlew.bat') -p $PSScriptRoot --console=plain assembleRelease exportTestClasses
if ($LASTEXITCODE -ne 0) { throw 'Gradle build failed' }
$apkPath = Join-Path (Split-Path $PSScriptRoot -Parent) 'MG-Home.apk'
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'build/outputs/apk/release/MGHome-release.apk') -Destination $apkPath -Force
& (Join-Path $env:ANDROID_HOME 'build-tools/35.0.0/apksigner.bat') verify --verbose $apkPath
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed' }
if ([IO.Path]::GetFullPath($BuildRoot) -ne [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '.build'))) {
    New-Item -ItemType Directory -Path $BuildRoot -Force | Out-Null
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot '.build/classes.jar') -Destination (Join-Path $BuildRoot 'classes.jar') -Force
}
if (Test-Path -LiteralPath ($apkPath+'.idsig')) { Remove-Item -LiteralPath ($apkPath+'.idsig') -Force }
Write-Output "APK ready: $apkPath"
