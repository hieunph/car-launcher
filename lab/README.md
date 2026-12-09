# Android 10 UI lab

Cấu hình và script của môi trường dùng để kiểm tra MG Home. Android 10/API29 Google Play x86_64, màn hình 1920×1200, DPI240, RAM4GB, 8vCPU, phân vùng dữ liệu32GiB. Không mô phỏng được MCU/CAN/Bluetooth và hiệu năng phần cứng TX8.

`profile.json` mô tả cấu hình hiện tại. `verification.json` và `android10-preview.png` là bằng chứng cấu hình ban đầu; không phải trạng thái ứng dụng/tài khoản hiện tại.

## Chạy

Cần Android SDK và bộ image/runtime tải riêng từ Google. Script không chứa dữ liệu ứng dụng, tài khoản, ổ đĩa AVD hoặc firmware TX8. Các tệp lớn này không nằm trong Git.

Mặc định script sử dụng `.local/tx8-emulator` dưới thư mục repo. Cấu trúc chuẩn bị:

```text
.local/tx8-emulator/
  images/android-29-playstore/x86_64/system.img
  runtime-35.6.11/emulator/emulator.exe
  avd/
```

Giải nén image API29 Google Play sao cho thư mục `x86_64` chứa `system.img`, `ramdisk.img` và các tệp đi kèm. Runtime35.6.11 được dùng riêng; nếu không có, script dùng emulator trong SDK đã cài.

```powershell
./lab/Start-TX8-Lab.ps1
# Dùng dữ liệu lab đã có trong workspace phát triển:
./lab/Start-TX8-Lab.ps1 -LabRoot 'C:/path/to/work/tx8-emulator'
./lab/Stop-TX8-Lab.ps1
```

Serial ADB là `emulator-5580`. `-Headless` chạy không có cửa sổ. Lựa chọn `Original` cần image Google APIs riêng tại `images/android-29/x86_64`; mặc định là `Media` dùng Google Play.

## Nguồn tải đã dùng

- [Android 10 Google Play image r09](https://dl.google.com/android/repository/sys-img/google_apis_playstore/x86_64-29_r09.zip), SHA1 `96569c901288b5c29f3699c481ac491eadf368d1`.
- [Android Emulator35.6.11 Windows](https://dl.google.com/android/repository/emulator-windows_x64-13610412.zip), SHA256 `0865071aecf3d90a5b967cb6cb0cd48bea0a58a26ef4953b32037671c129b7e9`.

APK Maps/YouTube/Music/WYN cài riêng qua nguồn chính thức. Waze ARM có thể không chạy trên image x86_64. Xem tài liệu kiểm tra ở thư mục gốc để biết phạm vi đã xác nhận.
