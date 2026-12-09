$ErrorActionPreference = 'Stop'
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
& $adb -s emulator-5580 emu kill
if ($LASTEXITCODE -ne 0) { throw 'Could not stop TX8 UI Lab. Check whether it is running.' }
