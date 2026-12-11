KHÔNG CÓ MÁY TÍNH KẾT NỐI XE (cập nhật 11/12/2026)
Dùng APK Extractor ngay trên TX8 để xuất Protocol data/CAN decoder, MainServer,
Car UI/Settings; xuất thêm launcher gốc và ứng dụng quản lý nguồn/tự chạy nếu có.
Ghi tên package thực tế và xuất cả base/split APK nếu công cụ hỗ trợ.
Chuyển tệp qua USB/chia sẻ; có thể kèm báo cáo Texpad Check.
Phần hướng dẫn ADB bên dưới chỉ dành cho trường hợp có máy tính kết nối.

TX8 — XUẤT APK ĐỂ BỔ SUNG DỮ LIỆU XE CHO MG HOME

1. Trên màn hình xe: bật ADB và cấp quyền cho máy tính bằng cách được
   nhà cung cấp màn hình hỗ trợ. Không đổi cấu hình hộp CAN đang hoạt động.
2. Máy tính cần Android SDK Platform Tools (adb.exe). Dùng adb devices
   để xem serial của đúng màn hình TX8; không chọn máy ảo.
3. Giải nén bộ công cụ, mở PowerShell tại thư mục vừa giải nén:

   powershell -ExecutionPolicy Bypass -File .\Export-TX8-Firmware.ps1 -Serial SERIAL_TX8 -AdbPath "C:\duong-dan\platform-tools\adb.exe"

   Thay SERIAL_TX8 và đường dẫn adb bằng giá trị thực tế. ExecutionPolicy
   chỉ áp dụng cho lần chạy này. Mặc định kết quả nằm trong .local\TX8-Firmware.

4. Script in đường dẫn ZIP và firmware-manifest.json. Báo cáo ghi số APK,
   tên package, phiên bản, APK tách (split) và SHA256. Nếu package lỗi hoặc
   APK bằng 0, đây chưa phải bộ firmware đầy đủ: kiểm tra kết nối/tên package.
5. Các tên mặc định: com.syu.canbus, com.syu.ms, com.syu.car, com.syu.settings.
   Car UI có thể nằm chung APK hoặc dùng tên khác. Nếu biết tên thực tế:

   .\Export-TX8-Firmware.ps1 -Serial SERIAL_TX8 -AdbPath "C:\duong-dan\adb.exe" -Packages @('ten.package.thuc.te')

   Có thể chạy Inspect-TX8-CAN.ps1 với cùng -Serial và -AdbPath để lấy bản
   nhận diện dịch vụ CAN. Script này chỉ tạo báo cáo; không xuất APK.

Có thể dùng APK Extractor trên màn hình xe nếu không có kết nối ADB.
Cần APK Protocol data/Canbus, Car UI/Settings và MainServer của chính
firmware TX8 đang dùng; tên hiển thị không nhất thiết trùng tên package.

PHẠM VI
Chỉ sao chép APK gốc và thông tin phiên bản cần phân tích. Không lấy dữ liệu
ứng dụng, tài khoản, VIN, vị trí hoặc logcat; không cài ứng dụng, root, ký lại
APK, đổi cài đặt hoặc gửi lệnh điều khiển xe. Không đưa APK hệ thống lên
GitHub công khai. Bộ công cụ không kèm APK của hãng.

Có APK chưa đồng nghĩa launcher có quyền kết nối dịch vụ hoặc ECU cung cấp
đủ thông số. Cần đối chiếu giao thức, quyền truy cập và dữ liệu trên xe thật.
MG Home 0.8.3: CAN hiện đọc cửa/TPMS theo profile đã triển khai; bốn thông số
động cơ Home hiện dùng ELM327 nếu ECU hỗ trợ. Chưa xác nhận phần cứng TX8 thật.
