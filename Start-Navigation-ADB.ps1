param(
    [Parameter(Mandatory=$true)][string]$Serial,
    [string]$AdbPath=(Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe')
)
$ErrorActionPreference='Stop'
function Adb-Checked([string[]]$Arguments) {
    $result=& $AdbPath -s $Serial @Arguments 2>&1
    if($LASTEXITCODE -ne 0){throw ($result | Out-String)}
    return ($result | Out-String).Trim()
}
if(!(Test-Path -LiteralPath $AdbPath)){throw 'Không tìm thấy adb. Truyền -AdbPath tới Android platform-tools/adb.exe.'}
if((Adb-Checked @('get-state')) -ne 'device'){throw 'Thiết bị chưa kết nối hoặc chưa cho phép ADB.'}
if((Adb-Checked @('shell','getprop','ro.build.version.sdk')) -ne '29'){throw 'Bản thử này dành cho Android 10/API29.'}
if((Adb-Checked @('shell','id','-u')) -ne '2000'){throw 'Cần ADB shell UID2000. Bản thử không chạy companion bằng root.'}
$mapsPath=& $AdbPath -s $Serial shell pm path com.google.android.apps.maps 2>$null | Out-String
$wazePath=& $AdbPath -s $Serial shell pm path com.waze 2>$null | Out-String
if(!$mapsPath.Trim().StartsWith('package:') -and !$wazePath.Trim().StartsWith('package:')){throw 'Cài Google Maps hoặc Waze trên thiết bị trước.'}
$apk=Join-Path $PSScriptRoot 'MG-Home-v0.7.3.apk'
$homeResolution=Adb-Checked @('shell','cmd','package','resolve-activity','--brief','-a','android.intent.action.MAIN','-c','android.intent.category.HOME')
$previousHome=@($homeResolution -split "`n" | ForEach-Object {$_.Trim()} | Where-Object {$_ -match '^[a-zA-Z0-9_.]+/[a-zA-Z0-9_.$]+$' -and $_ -notmatch '^android/'}) | Select-Object -Last 1
Adb-Checked @('install','--no-incremental','-r',$apk) | Write-Output
if($previousHome){Adb-Checked @('shell','cmd','package','set-home-activity',$previousHome) | Out-Null}
$packageLine=Adb-Checked @('shell','cmd','package','list','packages','-U','vn.tx8.waze.preview')
if($packageLine -notmatch '(?m)^package:vn\.tx8\.waze\.preview uid:(\d+)\s*$'){throw 'Không đọc được UID riêng của MG Waze Preview.'}
$launcherUid=$Matches[1]
if([int]$launcherUid -lt 10000 -or [int]$launcherUid -ge 100000){throw 'Bản thử hiện hỗ trợ ứng dụng trong user0.'}
$previousPid=& $AdbPath -s $Serial shell cat /data/local/tmp/mg-navigation-preview.pid 2>$null | Out-String
if($previousPid.Trim() -match '^\d+$') {
    $companionPid=$previousPid.Trim()
    $command=& $AdbPath -s $Serial shell cat "/proc/$companionPid/cmdline" 2>$null | Out-String
    if($command.Contains('vn.tx8.bridge.NavigationBridge')){Adb-Checked @('shell','kill',$companionPid) | Out-Null}
}
Adb-Checked @('push',$apk,'/data/local/tmp/mg-navigation-preview.apk') | Write-Output
Adb-Checked @('shell','chmod','600','/data/local/tmp/mg-navigation-preview.apk') | Out-Null
Adb-Checked @('shell','am','start','-W','-n','vn.tx8.waze.preview/vn.tx8.home.HomeActivity') | Write-Output
$launch='CLASSPATH=/data/local/tmp/mg-navigation-preview.apk nohup app_process / vn.tx8.bridge.NavigationBridge {0} > /data/local/tmp/mg-navigation-preview.log 2>&1 < /dev/null & echo $! > /data/local/tmp/mg-navigation-preview.pid' -f $launcherUid
Adb-Checked @('shell',$launch) | Out-Null
$log=''
for($attempt=0;$attempt -lt 20;$attempt++) {
    Start-Sleep -Milliseconds 500
    $log=Adb-Checked @('shell','cat','/data/local/tmp/mg-navigation-preview.log')
    if($log.Contains('MG_NAVIGATION_BRIDGE_READY')){break}
}
if(!$log.Contains('MG_NAVIGATION_BRIDGE_READY')){throw "Companion chưa sẵn sàng. Log thiết bị: $log"}
Write-Output $log
Write-Output 'Đã gửi companion. Google Maps, Waze, YouTube và YouTube Music dùng khung native trong Home. Chưa tự đổi Home mặc định.'
