param(
    [Parameter(Mandatory=$true)][string]$Serial,
    [string]$AdbPath=(Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe')
)
$ErrorActionPreference='Stop'
$pidLine=& $AdbPath -s $Serial shell cat /data/local/tmp/mg-navigation-preview.pid 2>$null | Out-String
if($pidLine.Trim() -notmatch '^\d+$'){Write-Output 'Không có PID companion đã lưu.';exit 0}
$companionPid=$pidLine.Trim()
$command=& $AdbPath -s $Serial shell cat "/proc/$companionPid/cmdline" 2>$null | Out-String
if(!$command.Contains('vn.tx8.bridge.NavigationBridge')){Write-Output 'Companion đã dừng hoặc PID đã đổi; không dừng tiến trình khác.';exit 0}
& $AdbPath -s $Serial shell kill $companionPid
if($LASTEXITCODE -ne 0){throw 'Không dừng được companion.'}
Write-Output 'Đã dừng companion của MG Home Preview. Có thể chọn lại MG Home 0.6 trong cài đặt Home mặc định.'
