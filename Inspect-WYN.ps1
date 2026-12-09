param([Parameter(Mandatory=$true)][string]$Serial,[string]$AdbPath=(Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'))
$ErrorActionPreference='Stop'
function Read-Adb([string[]]$Arguments){$value=& $AdbPath -s $Serial @Arguments 2>&1;if($LASTEXITCODE -ne 0){throw ($value|Out-String)};return ($value|Out-String)}
if((Read-Adb @('get-state')).Trim() -ne 'device'){throw 'Chưa có thiết bị ADB sẵn sàng.'}
$package=Read-Adb @('shell','dumpsys','package','com.wynauto.wyn')
$versions=@($package -split "`n" | Where-Object {$_ -match '^\s*(versionCode=|versionName=|primaryCpuAbi=)' } | ForEach-Object {$_.Trim()})
if($versions.Count -eq 0){throw 'Chưa cài WYN com.wynauto.wyn trên thiết bị.'}
$widgets=Read-Adb @('shell','dumpsys','appwidget')
$services=Read-Adb @('shell','dumpsys','activity','services','com.wynauto.wyn')
[pscustomobject]@{
    Package='com.wynauto.wyn'
    Version=$versions
    OverlayPermission=(Read-Adb @('shell','appops','get','com.wynauto.wyn','SYSTEM_ALERT_WINDOW')).Trim()
    WidgetProviderFound=($widgets -match 'com\.wynauto\.wyn')
    OverlayServiceRunning=($services -match 'ServiceRecord[^\r\n]+OverlayService')
    LocationServiceRunning=($services -match 'ServiceRecord[^\r\n]+GeolocatorLocationService')
    CarServiceDeclared=($package -match 'WynCarAppService')
    Note='Kiểm tra phần mềm; không xác nhận dữ liệu GPS/biển báo hoặc cảnh báo ngoài đường.'
} | ConvertTo-Json -Depth 3
