param([switch]$Headless, [ValidateSet('Original','Media')][string]$Profile='Media', [ValidateSet('swiftshader_indirect','angle_indirect','host','guest')][string]$GpuMode='swiftshader_indirect', [string]$LabRoot=(Join-Path (Split-Path $PSScriptRoot -Parent) '.local\tx8-emulator'))
$ErrorActionPreference = 'Stop'
$workspace = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$labRoot = [IO.Path]::GetFullPath($LabRoot)
$sdkRoot = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$emulator = Join-Path $sdkRoot 'emulator\emulator.exe'
$mediaRuntime=Join-Path $labRoot 'runtime-35.6.11\emulator\emulator.exe'
if(Test-Path -LiteralPath $mediaRuntime){$emulator=$mediaRuntime}
$adb = Join-Path $sdkRoot 'platform-tools\adb.exe'
$avdRoot = Join-Path $labRoot 'avd'
$avdName = if($Profile -eq 'Media'){'TX8_MEDIA_API29'}else{'TX8_UI_API29'}
$deviceRoot = Join-Path $avdRoot ($avdName + '.avd')
$imageRoot = Join-Path $labRoot $(if($Profile -eq 'Media'){'images\android-29-playstore\x86_64'}else{'images\android-29\x86_64'})
$playStore = if($Profile -eq 'Media'){'true'}else{'false'}
$tagId = if($Profile -eq 'Media'){'google_apis_playstore'}else{'google_apis'}
$logRoot = Join-Path $labRoot 'logs'
if (!(Test-Path -LiteralPath $emulator)) { throw "Android Emulator not found: $emulator" }
if (!(Test-Path -LiteralPath (Join-Path $imageRoot 'system.img'))) { throw "Android 10 system image is missing: $imageRoot" }
New-Item -ItemType Directory -Path $deviceRoot,$logRoot,(Join-Path $labRoot 'android-home') -Force | Out-Null
$env:ANDROID_SDK_ROOT = $sdkRoot
$env:ANDROID_AVD_HOME = $avdRoot
$env:ANDROID_USER_HOME = Join-Path $labRoot 'android-home'
$env:ANDROID_EMULATOR_HOME = $env:ANDROID_USER_HOME
$avdIndex = "avd.ini.encoding=UTF-8`npath=$deviceRoot`ntarget=android-29`n"
Set-Content -LiteralPath (Join-Path $avdRoot ($avdName + '.ini')) -Value $avdIndex -Encoding utf8
$config = @"
AvdId=$avdName
avd.ini.displayname=Texpad TX8 UI Lab - Android 10
avd.ini.encoding=UTF-8
PlayStore.enabled=$playStore
abi.type=x86_64
tag.id=$tagId
tag.display=Google APIs
image.sysdir.1=$imageRoot\
hw.cpu.arch=x86_64
hw.cpu.ncore=8
hw.ramSize=4096
vm.heapSize=256
disk.dataPartition.size=32G
hw.lcd.width=1920
hw.lcd.height=1200
hw.lcd.density=240
hw.initialOrientation=landscape
hw.mainKeys=no
hw.keyboard=yes
hw.dPad=no
hw.trackBall=no
hw.battery=no
hw.gps=yes
hw.accelerometer=no
hw.sensors.orientation=no
hw.sensors.proximity=no
hw.camera.back=none
hw.camera.front=none
hw.audioInput=no
hw.sdCard=no
hw.gpu.enabled=yes
hw.gpu.mode=swiftshader_indirect
showDeviceFrame=no
skin.dynamic=yes
skin.name=1920x1200
runtime.network.latency=none
runtime.network.speed=full
fastboot.forceColdBoot=yes
fastboot.forceFastBoot=no
"@
Set-Content -LiteralPath (Join-Path $deviceRoot 'config.ini') -Value $config -Encoding utf8
$devices = & $adb devices 2>&1 | Out-String
if ($devices -match 'emulator-5580\s+(device|offline)') {
    Write-Output 'TX8 UI Lab is already running on emulator-5580.'
    exit 0
}
$emulatorArgs = @('-avd',$avdName,'-port','5580','-no-snapshot','-no-boot-anim','-gpu',$GpuMode,'-feature','-Vulkan')
if ($Headless) { $emulatorArgs += '-no-window' }
$emulatorProcess = Start-Process -FilePath $emulator -ArgumentList $emulatorArgs -WindowStyle Hidden -RedirectStandardOutput (Join-Path $logRoot 'emulator.stdout.log') -RedirectStandardError (Join-Path $logRoot 'emulator.stderr.log') -PassThru
Write-Output "Started TX8 UI Lab, process $($emulatorProcess.Id). First boot can take several minutes."
Write-Output "ADB target: emulator-5580. Logs: $logRoot"
