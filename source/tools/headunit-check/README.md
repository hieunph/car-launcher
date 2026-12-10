# Texpad Check

APK chẩn đoán độc lập cho bước xác nhận firmware TX8, Android 8 trở lên. Không yêu cầu ADB hoặc máy tính khi dùng trên xe. Không yêu cầu quyền Android, không chạy root, không gửi lệnh CAN và không thay đổi launcher/cấu hình hệ thống.

Đọc API thực tế, các thuộc tính FYT theo danh sách cố định, dịch vụ SYU, các ứng dụng HOME và SHA-256 chứng thư ký của nền tảng. Chỉ đối chiếu chứng thư công khai AOSP `platform` và `testkey`; kết quả này không chứng minh quyền nhúng Maps hoặc khả năng cài bản hệ thống. Không nhận diện nền tảng chỉ từ chipset.

Cài APK, mở **Texpad Check**, đợi kết quả rồi chọn **Lưu báo cáo** để lưu vào USB/thư mục chọn được, hoặc **Chia sẻ**/**Sao chép**. Nếu firmware không có trình lưu tệp, dùng hai nút còn lại. Báo cáo chứa nhận diện firmware, không chứa tài khoản, serial, Android ID hoặc vị trí. Không có quyền mạng.

Build bằng `Build.ps1 -SdkRoot <SDK> -SigningKey <development-keystore> -OutputApk <APK>`. Dùng JDK 17, Android platform 34 và build-tools 34.0.0. Khóa phát triển hiện tại có alias `androiddebugkey`; APK kiểm tra có package riêng `vn.tx8.firmwarecheck`, không cập nhật hoặc thay thế MG Home.

Nguồn nghiên cứu: https://github.com/vasyl91/FYT-Launcher-Mod , https://github.com/Vasilich/FYT_CustomService , chứng thư AOSP tại https://android.googlesource.com/platform/build/+/refs/heads/main/target/product/security/ . Mã công cụ được viết riêng; không sao chép mã launcher bên ngoài.

Cơ chế tìm được ngày 2026-12-10: FYT Launcher Mod có bản ký trùng nền tảng + shared UID hệ thống để dùng ActivityView trên Android 8–10; PiP native FYT dùng extra `force_pip` và thuộc tính `sys.lsec.pip_rect`/`sys.lsec.force_pip`, có thể làm Maps thu gọn giao diện. Cơ chế ngủ/thức cần đối chiếu ACC và hạn chế autolaunch/secondary launch của Unisoc, không thể suy ra từ BOOT_COMPLETED. Chưa xác nhận firmware TX8 thật thuộc nhóm nào. Công cụ chỉ đọc thêm hai thuộc tính PiP và dấu hiệu lớp AppPowerSaveConfig, không gọi setter hoặc thử mở PiP.

Kiểm tra trên emulator Android 10/API29 không phải FYT: đọc được chứng thư android đúng với đối chiếu package, không nhận nhầm là FYT dù có lớp ActivityView; lưu báo cáo UTF-8 qua DocumentsUI và mở hộp chia sẻ thành công. APK không có uses-permission. Kiểm tra này chưa thay thế thử trên xe thật.
