# car-launcher · MG Home

Launcher Android native dành cho màn hình Texpad TX8 Limited, thiết kế theo xe MG HS. Bản phát triển hiện tại: **0.7.3**, Android 10, màn hình ngang 1920 × 1200.

- Giao diện sáng/tối, logo MG, hình xe cá nhân hóa, cấu hình trong Cài đặt.
- YouTube và YouTube Music có lựa chọn mở trong launcher hoặc ứng dụng riêng.
- Khung ứng dụng native cho Google Maps/Waze/YouTube/Music qua ADB companion; không dùng WebView.
- Tốc độ và áp suất bốn lốp ngay trên Home; chạm hình xe xem thông số chi tiết.
- Ô cảnh báo tốc độ riêng dưới bản đồ/media, hỗ trợ sáng/tối và ẩn/hiện trong Cài đặt. UI WYN hiện hiển thị trạng thái chưa kết nối.
- Bộ đọc CAN FYT MG HS và OBD ELM327 Bluetooth Classic SPP, quản lý nguồn và tự kết nối lại.

CAN/OBD đã có kiểm tra giao thức và dữ liệu mẫu. **Chưa xác nhận trên TX8, hộp CAN hoặc ELM327 thật.** Áp suất lốp cần CAN tương thích; bộ PID OBD chuẩn trong bản này không cung cấp TPMS. Không có dữ liệu thì hiển thị dấu “—”. WYN đang ở giai đoạn thiết kế giao diện, tích hợp dữ liệu thực sẽ làm sau.

## Build trên Windows

Cần JDK 17, Android SDK Platform 34 và Build Tools 34.0.0. Không cần Gradle.

```powershell
./source/build.ps1 -SdkRoot "$env:LOCALAPPDATA/Android/Sdk" -JdkRoot 'C:/Program Files/Java/jdk-17'
```

APK được tạo ở thư mục gốc. Build đầu tiên tự tạo khóa phát triển trong `source/.build/`; khóa và APK không được đưa vào Git. Muốn cài cập nhật bản đã có, cần dùng cùng khóa ký trước đó qua `-BuildRoot`.

```powershell
./Start-Navigation-ADB.ps1 -Serial <serial-Android-10>
```

Script cài APK và khởi động companion bằng ADB shell UID2000. Không cần root và không tự đổi launcher mặc định trên xe. Companion cần khởi động lại sau khi Android reboot; CAN/OBD dùng dịch vụ riêng trong app. Các ứng dụng ngoài phải được cài riêng từ nguồn chính thức.

## Kiểm tra

```powershell
./source/tests/Test-Core.ps1 -BuildDirectory ./source/.test-build
./source/tests/Test-CanBinder.ps1 -Serial <serial-Android> -BuildDirectory ./source/.binder-test-build
```

Bộ core có 36 kiểm tra; Binder có 26 kiểm tra trên Android với fixture cục bộ. Đây không phải phép thử xe thật. Chi tiết kết quả và giới hạn trong [Kiem-tra.txt](Kiem-tra.txt).

## Mã nguồn

| Thư mục | Nội dung |
| --- | --- |
| `source/java/vn/tx8/home` | Home, giao diện xe, điều khiển media |
| `source/java/vn/tx8/embed` | Khung ứng dụng Android native |
| `source/java/vn/tx8/bridge` | ADB companion giới hạn ứng dụng/client UID |
| `source/java/vn/tx8/vehicle` | Dịch vụ CAN/OBD, cài đặt và trang thông số |
| `source/java/vn/tx8/vehicle/core` | Giải mã ELM327, profile CAN, quản lý số đo |
| `source/tests` | Kiểm tra giao thức và Binder |

Hướng dẫn sử dụng: [Huong-dan.txt](Huong-dan.txt). Phạm vi CAN/OBD và tham chiếu giao thức: [CAN-va-OBD.txt](CAN-va-OBD.txt). Nguồn tài nguyên và ghi chú hình xe: [ASSETS.txt](source/ASSETS.txt). Hình xe là render bitmap tĩnh, không phải mô hình 3D tương tác. MG và tên/biểu tượng các ứng dụng thuộc chủ sở hữu tương ứng; dự án không đại diện cho các hãng đó.

Khảo sát WYN: [kết quả thử bong bóng và phân tích khả năng làm cầu nối](docs/WYN-integration.md). Bong bóng WYN đã chạy trên Home, còn ô cảnh báo do launcher vẽ chưa nhận dữ liệu WYN.

Tệp bàn giao: [APK và gói ZIP 0.7.3](releases/0.7.3/README.md). Ảnh giao diện nằm trong [Screenshots](Screenshots); cấu hình và script máy ảo trong [lab](lab/README.md).
