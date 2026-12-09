param(
    [Parameter(Mandatory=$true)][string]$Serial,
    [string]$AdbPath=(Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'),
    [string]$ReportDirectory=(Join-Path $PSScriptRoot 'CAN-Report')
)
$ErrorActionPreference='Stop'
function Read-Adb([string[]]$Arguments) {
    $lines=& $AdbPath -s $Serial @Arguments 2>&1
    if($LASTEXITCODE -ne 0){throw ($lines | Out-String)}
    ($lines | Out-String).Trim()
}
if((Read-Adb @('get-state')) -ne 'device'){throw 'Thiết bị chưa cho phép ADB.'}
New-Item -ItemType Directory -Path $ReportDirectory -Force | Out-Null
# Read-only inventory. No logcat, account information, VIN, location, serial number,
# vehicle control broadcasts, service calls, firmware changes or root access.
$report=[ordered]@{
    schema=1
    collectedAt=(Get-Date -Format o)
    purpose='Read-only TX8 CAN integration discovery; not live vehicle telemetry'
    android=Read-Adb @('shell','getprop','ro.build.version.release')
    api=Read-Adb @('shell','getprop','ro.build.version.sdk')
    hardware=Read-Adb @('shell','getprop','ro.hardware')
    deviceModel=Read-Adb @('shell','getprop','ro.product.model')
    protocolFromUserPhotos='SAIC-RZ-07-0122-B1 (not read live)'
    candidates=@()
    binderServices=@()
}
$names=(Read-Adb @('shell','pm','list','packages')) -split "`n" | ForEach-Object {($_ -replace '^package:','').Trim()} | Where-Object {$_ -match '(?i)(^com\.syu\.|canbus|canbox|\.fyt\.|\.sci\.|\.sai\.|\.carui|\.carservice|\.yin\.)'}
foreach($name in $names){
    if($name -notmatch '^[A-Za-z0-9_.]+$'){continue}
    $dump=Read-Adb @('shell','dumpsys','package',$name)
    $version=[regex]::Match($dump,'(?m)^\s*versionName=(.+)$').Groups[1].Value.Trim()
    $path=Read-Adb @('shell','pm','path',$name)
    $components=@($dump -split "`n" | Where-Object {$_ -match '(?i)(permission\.[A-Z_]*(CAN|CAR|MCU)|^[\s\da-f]+[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+|Service Resolver Table|Receiver Resolver Table|Activity Resolver Table)'})
    $report.candidates+=@{package=$name;version=$version;apkPaths=@($path -split "`n");componentMetadata=$components}
}
$report.binderServices=@((Read-Adb @('shell','service','list')) -split "`n" | Where-Object {$_ -match '(?i)(canbus|canbox|syu|fyt|mcu|carservice)'})
$file=Join-Path $ReportDirectory 'TX8-CAN-inventory.json'
$report | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $file -Encoding UTF8
Write-Output "Saved read-only inventory: $file"
Write-Output "CAN-related package candidates: $($report.candidates.Count). This does not prove a usable CAN API or live telemetry."
