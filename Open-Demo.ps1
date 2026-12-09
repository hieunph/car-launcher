$ErrorActionPreference='Stop'
$adb=Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
$devices=& $adb devices 2>&1 | Out-String
if($devices -notmatch 'emulator-5580\s+device') {
    $labScript=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\Texpad-TX8-Lab\Start-TX8-Lab.ps1'))
    if(!(Test-Path -LiteralPath $labScript)){$labScript=Join-Path $PSScriptRoot 'lab\Start-TX8-Lab.ps1'}
    if(!(Test-Path -LiteralPath $labScript)){throw 'Mở máy ảo Android10 đã tạo, rồi chạy Start-Navigation-ADB.ps1 với serial máy ảo.'}
    & $labScript
    $deadline=(Get-Date).AddMinutes(2)
    do {
        Start-Sleep -Milliseconds 500
        $boot=& $adb -s emulator-5580 shell getprop sys.boot_completed 2>$null | Out-String
    } while($boot.Trim() -ne '1' -and (Get-Date) -lt $deadline)
    if($boot.Trim() -ne '1'){throw 'Máy ảo chưa boot xong. Thử chạy lại sau.'}
}
& (Join-Path $PSScriptRoot 'Start-Navigation-ADB.ps1') -Serial emulator-5580 -AdbPath $adb
& $adb -s emulator-5580 shell cmd package set-home-activity vn.tx8.waze.preview/vn.tx8.home.HomeActivity
& $adb -s emulator-5580 shell am start -W --display 0 -n vn.tx8.waze.preview/vn.tx8.home.HomeActivity
Write-Output 'MG Home 0.7.3 đang mở trên máy ảo. Chạm Nhạc hoặc YouTube để mở trong khung; chạm nút bản đồ để quay lại dẫn đường.'
