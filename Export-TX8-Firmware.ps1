[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][ValidatePattern('^[A-Za-z0-9._:-]+$')][string]$Serial,
    [string]$AdbPath=(Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'),
    [string[]]$Packages=@('com.syu.canbus','com.syu.ms','com.syu.car','com.syu.settings'),
    [string]$OutputDirectory=(Join-Path $PSScriptRoot '.local\TX8-Firmware')
)
$ErrorActionPreference='Stop'
# APK binaries and selected firmware metadata only. No app-data backup, installation,
# settings changes, root, logcat, VIN, location, vehicle commands or account data.
if(!$Packages -or $Packages.Count -eq 0){throw 'Cần ít nhất một tên package.'}
foreach($package in $Packages){if($package -notmatch '^[A-Za-z0-9_]+(\.[A-Za-z0-9_]+)+$'){throw "Tên package không hợp lệ: $package"}}
if(!(Test-Path -LiteralPath $AdbPath -PathType Leaf)){throw 'Không tìm thấy adb. Truyền -AdbPath tới Android platform-tools/adb.exe.'}
$AdbPath=(Resolve-Path -LiteralPath $AdbPath).Path
function Read-Adb([string[]]$Arguments){
    $result=& $AdbPath -s $Serial @Arguments 2>&1
    if($LASTEXITCODE -ne 0){throw ($result | Out-String).Trim()}
    return ($result | Out-String).Trim()
}
if((Read-Adb -Arguments @('get-state')) -ne 'device'){throw 'Thiết bị chưa kết nối hoặc chưa cấp quyền ADB.'}
$installed=@((Read-Adb -Arguments @('shell','pm','list','packages')) -split "`n" | ForEach-Object {($_ -replace '^package:','').Trim()})
$root=[IO.Path]::GetFullPath($OutputDirectory)
$runName='TX8-'+[DateTime]::UtcNow.ToString('yyyyMMdd-HHmmss')+'-'+[guid]::NewGuid().ToString('N').Substring(0,6)
$runDirectory=[IO.Path]::GetFullPath((Join-Path $root $runName))
if(!$runDirectory.StartsWith($root.TrimEnd('\')+'\',[StringComparison]::OrdinalIgnoreCase)){throw 'Thư mục xuất vượt khỏi thư mục đích.'}
New-Item -ItemType Directory -Path $runDirectory -Force | Out-Null
$report=[ordered]@{
    schema=1
    collectedAtUtc=[DateTime]::UtcNow.ToString('o')
    purpose='TX8 firmware APK interoperability analysis; no user-data export'
    android=Read-Adb -Arguments @('shell','getprop','ro.build.version.release')
    api=Read-Adb -Arguments @('shell','getprop','ro.build.version.sdk')
    deviceModel=Read-Adb -Arguments @('shell','getprop','ro.product.model')
    firmware=Read-Adb -Arguments @('shell','getprop','ro.build.display.id')
    packages=@()
    apkCount=0
    failedPackageCount=0
    missingPackages=@()
}
foreach($package in @($Packages | Select-Object -Unique)){
    if($installed -notcontains $package){$report.missingPackages+=@($package);continue}
    $entry=[ordered]@{package=$package;status='collecting';versionName='';versionCode='';apks=@();error=''}
    try{
        $dump=Read-Adb -Arguments @('shell','dumpsys','package',$package)
        $entry.versionName=[regex]::Match($dump,'(?m)^\s*versionName=([^\r\n]+)').Groups[1].Value.Trim()
        $entry.versionCode=[regex]::Match($dump,'(?m)^\s*versionCode=(\S+)').Groups[1].Value
        $pathText=Read-Adb -Arguments @('shell','pm','path',$package)
        $paths=@($pathText -split "`n" | Where-Object {$_ -match '^package:'} | ForEach-Object {($_ -replace '^package:','').Trim()})
        if($paths.Count -eq 0){throw 'Package đã cài nhưng không trả về đường dẫn APK.'}
        $packageDirectory=Join-Path $runDirectory $package
        New-Item -ItemType Directory -Path $packageDirectory -Force | Out-Null
        $index=0
        foreach($remote in $paths){
            if($remote -notmatch '^/(system|system_ext|product|vendor|odm|oem|data/app|mnt/expand)/.+\.apk$' -or $remote.Contains('..') -or $remote -match '[\r\n]'){throw 'Đường dẫn trả về không thuộc vùng APK ứng dụng được hỗ trợ.'}
            $originalName=[IO.Path]::GetFileName($remote)
            $fileName=if($originalName -match '^[A-Za-z0-9_.-]+\.apk$'){$originalName}else{'part-'+$index+'.apk'}
            $destination=Join-Path $packageDirectory $fileName
            if(Test-Path -LiteralPath $destination){throw 'Trùng tên APK trong cùng package; dừng để tránh ghi đè.'}
            Read-Adb -Arguments @('pull',$remote,$destination) | Out-Null
            $file=Get-Item -LiteralPath $destination
            if($file.Length -eq 0){throw 'APK tải về rỗng.'}
            $entry.apks+=@([ordered]@{file=$package+'/'+$fileName;originalName=$originalName;bytes=$file.Length;sha256=(Get-FileHash -LiteralPath $destination -Algorithm SHA256).Hash})
            $report.apkCount++;$index++
        }
        $entry.status='exported'
    }catch{
        $entry.status='failed';$entry.error=$_.Exception.Message;$report.failedPackageCount++
    }
    $report.packages+=@($entry)
}
$report['status']=if($report.apkCount -eq 0){'no_apks'}elseif($report.failedPackageCount -gt 0){'partial'}else{'collected'}
$manifest=Join-Path $runDirectory 'firmware-manifest.json'
[IO.File]::WriteAllText($manifest,($report | ConvertTo-Json -Depth 10),[Text.UTF8Encoding]::new($false))
$readme=@'
TX8 FIRMWARE EXPORT
This folder contains original APK files and selected version metadata, not app data.
All split APKs returned by Android Package Manager are collected. SHA256 hashes are
recorded in firmware-manifest.json. APKs have not been modified or re-signed.

Missing package names do not prove missing car functionality: the decoder and car UI
can be in the same APK or use other package names. A partial export needs review.
This collection does not prove a usable CAN API, permission to bind it, or live data.
Keep system APKs out of the public source repository; share only for this analysis.
'@
[IO.File]::WriteAllText((Join-Path $runDirectory 'README.txt'),$readme,[Text.UTF8Encoding]::new($false))
$archive=Join-Path $root ($runName+'.zip')
Compress-Archive -Path (Join-Path $runDirectory '*') -DestinationPath $archive
Write-Output "APK đã xuất: $($report.apkCount); package lỗi: $($report.failedPackageCount)."
if($report.failedPackageCount -gt 0){Write-Warning 'Gói xuất chưa đầy đủ. Xem lỗi từng package trong firmware-manifest.json và chạy lại sau khi kiểm tra kết nối.'}
if($report.apkCount -eq 0){Write-Warning 'Không tìm thấy APK theo các tên mặc định. Đây chỉ là báo cáo trống; kiểm tra tên package thực tế trên TX8.'}
if($report.missingPackages.Count -gt 0){Write-Output ('Package không có: '+($report.missingPackages -join ', '))}
Write-Output "Báo cáo: $manifest"
Write-Output "Gói xuất: $archive"
