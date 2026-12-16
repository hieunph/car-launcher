# car-launcher · MG Home

Launcher Android native dành cho màn hình Texpad TX8 Limited, thiết kế theo xe MG HS. Bản phát triển hiện tại: **0.18.4 TX8**, Android 10, màn hình ngang 1920 × 1200.

- Giao diện sáng/tối, logo MG, hình xe cá nhân hóa, cấu hình trong Cài đặt. [Thiết kế 0.8.0](docs/UI-0.8.0.md) bổ sung thanh thông tin chung, thẻ xe/media gọn, dock biểu tượng nét và bộ chọn ứng dụng trực tiếp.
- Dock đánh dấu ứng dụng được chọn cho khung Home; thẻ và nút có phản hồi chạm, Home xuất hiện theo nhịp ngắn và bảng cài đặt có chuyển cảnh. Cài đặt > Chuyển động giao diện có chế độ giảm chuyển động.
- YouTube và YouTube Music có lựa chọn mở trong launcher hoặc ứng dụng riêng.
- YouTube Music là ứng dụng nhạc mặc định. Khi chưa cài, nút nhạc dẫn tới trang cài từ Google Play; không tự chuyển sang Google Play Music. Có thể chọn trình phát khác trong Cài đặt.
- Bản đồ MapLibre native đã nằm trong APK, tải nền vector OpenStreetMap qua HTTPS từ [OpenFreeMap](https://openfreemap.org/quick_start/); không cần ADB, WebView, máy tính hay Google Maps. Góc nhìn ban đầu ở TP.HCM. Khi mở lại, bản đồ dùng góc nhìn đã lưu hoặc vị trí GPS khi bật theo xe. Có kéo/zoom/xoay, giao diện sáng/tối, ghim tọa độ và ghi công nguồn ngay trên bản đồ. Đã có tìm địa điểm Photon, điểm lưu/gần đây, tuyến ô tô OSRM và dẫn đường trực quan tiếng Việt theo GPS. Bản 0.12.0 có mở rộng bản đồ, dẫn đường nền với thông báo Dừng, Nhà/Công ty, sao lưu điểm lưu, tuyến thay thế khi có và điểm dừng từng chặng; zoom theo rẽ, Bắc/hướng xe và sáng/tối theo giờ. Đã kiểm thử trên Android 10 giả lập. [Phạm vi 0.12.0](docs/UI-0.12.0.txt).
- Bản 0.13.0 thêm cây xăng/bãi đỗ từ OSM qua Overpass: dọc tối đa30km chặng phía trước hoặc quanh đích cuối2km; xem marker, thêm điểm dừng trong khi dẫn đường và giữ tuyến cũ nếu tính thất bại. Cache có thời điểm, lọc riêng tư/cấm ô tô; chưa có giá nhiên liệu/chỗ đỗ trống hay thời gian ghé qua thực tế. [Thao tác và nguồn 0.13.0](docs/UI-0.13.0.txt).
- Bản 0.14.0 so sánh km/phút lái phát sinh khi ghé tiện ích bằng hai tuyến OSRM từ cùng điểm xuất phát, giữ các điểm dừng còn lại. So sánh3 điểm/lần, tính thêm hoặc từng điểm, xếp theo thời gian tăng thêm; lỗi không trở thành0, tự bỏ kết quả cũ khi vị trí/hành trình đổi. Chưa gồm thời gian dừng và giao thông trực tiếp. [Chi tiết0.14.0](docs/UI-0.14.0.txt).
- Bản 0.18.0 thu gọn thẻ nhạc khi trình phát chưa hỗ trợ điều khiển, chỉ hiện nút xem toàn tuyến sau khi tính tuyến và chuyển đổi ứng dụng sang Cài đặt → Ứng dụng trong khung Home. Mục Cửa & nắp hiển thị ảnh theo trạng thái CAN của bộ phận được chọn.
- Bản 0.17.0 thêm làn và lối ra khi nguồn có dữ liệu, báo trước bước rẽ gần, tránh phí/cao tốc qua Valhalla, so sánh tuyến, tải vùng ngoại tuyến và lớp lưu lượng/sự cố TomTom với API key của người dùng. [Cách dùng 0.17.0](docs/UI-0.17.0.md).
- Khi theo xe, bản đồ xoay theo hướng di chuyển từ GPS và giữ hướng gần nhất khi xe dừng. Nút ↑/N đổi giữa hướng xe và hướng Bắc. Xem toàn tuyến đưa bản đồ về góc nhìn từ trên xuống, nút vị trí đưa về chế độ theo xe.
- Home ưu tiên vòng tua, nhiệt độ nước làm mát, điện áp ECU và nhiên liệu; lấy ELM327 theo PID ECU công bố, ghi rõ nguồn cả khi chưa có số đo. Bốn PID đã có bộ đọc ELM327; CAN TX8 chưa có mapping xác nhận cho bốn thông số này. Tốc độ cảnh báo dùng WYN; TPMS vẫn ở trang chi tiết xe.
- Bộ xem360° có36 góc danh nghĩa10°; thêm24 ảnh CGI, nạp trước lân cận theo hướng kéo, cache20MiB và cập nhật riêng hình xe khi xoay. [Chi tiết0.8.5](docs/UI-0.8.5.md). Kéo, thu/phóng hai ngón, chọn hướng, mở rộng và xoay một vòng vẫn giữ các thao tác của [0.8.4](docs/UI-0.8.4.md).
- Màn hình xe bổ sung lối tắt Capo/Cửa/Cốp/Lốp, áp suất quanh bốn bánh với lựa chọn kPa/bar/psi và bảng động cơ 2×2. [Tham khảo Tesla, Xiaomi, Geely và phạm vi áp dụng](docs/UI-0.8.6.md).
- Màn hình xem xe có bộ xoay 360° qua 36 ảnh CGI, các điểm chọn lốp và ảnh mở riêng bốn cửa, capo, cốp. Ảnh cửa dùng đúng bên trái/phải và bản lề ở mép trước. Hình mở chỉ hiện khi CAN báo bộ phận đang mở.
- Ô cảnh báo dưới bản đồ/media hiển thị riêng tốc độ hiện tại và giới hạn tốc độ, hỗ trợ sáng/tối và ẩn/hiện trong Cài đặt. Đọc tốc độ và biển giới hạn từ bong bóng WYN chính thức qua kết nối Trợ năng do người dùng bật; thiếu dữ liệu hiện —.
- Bộ đọc CAN FYT MG HS và OBD ELM327 Bluetooth Classic SPP, quản lý nguồn và tự kết nối lại.
- Home hiển thị nhiệt độ đặt trái/phải, cấp quạt và A/C. Nút chỉnh chỉ hoạt động với MainServer và profile MG HS RZC đã đối chiếu khi có dữ liệu CAN tương ứng. Mục Thông tin xe có lối tắt mở bảng điều hòa gốc TX8.

CAN/OBD đã có kiểm tra giao thức và dữ liệu mẫu. **Chưa xác nhận trên TX8, hộp CAN hoặc ELM327 thật.** Áp suất và nhiệt độ lốp cần CAN MG HS RZC tương thích; bộ PID OBD chuẩn trong bản này không cung cấp TPMS. Không có dữ liệu thì hiển thị dấu “—”. Đã kiểm tra luồng bong bóng WYN 2.4.0 vào ô Home trên máy ảo ngầm; chưa xác nhận tốc độ khi xe chạy hoặc biển báo kế tiếp ngoài đường.

Ưu tiên hiện tại: hoàn thiện UI. Bộ xem xe sử dụng ảnh; mô hình3D sẽ triển khai sau cùng. [Ghi chú0.9.1](docs/UI-0.9.1.md).

Quyết định 11/12/2026: dùng **MapLibre Native** cho bản đồ tích hợp, không ADB/WebView, không cần giọng nói. Đã có lớp bản đồ/GPS từ 0.10.0; 0.11.0 bổ sung tìm kiếm Photon và tuyến OSRM theo nguồn cộng đồng dùng nhẹ. Có thể đổi máy chủ HTTPS trong app, cần nguồn riêng trước khi phân phối rộng. Đã nhận APK hệ thống TX8 và Launcher34 để đối chiếu CAN, firmware và cơ chế tự khởi động. [Ghi chú và bước tiếp theo](docs/MapLibre-plan.txt).

[Chuẩn hóa nguồn CAN/ELM327 trong 0.9.2](docs/UI-0.9.2.txt): CAN đọc cửa/cốp và TPMS; bốn chỉ số động cơ dùng ELM327, tốc độ cảnh báo dùng WYN. Bản 0.18.2 bổ sung cảnh báo từng lốp và nhiệt độ đặt điều hòa từ CAN. Trạng thái capo đang chờ xác nhận.

## Build trên Windows

Cần JDK17, Android SDK Platform35 và Build Tools35.0.0. Gradle Wrapper8.13 có checksum và AGP8.9.2 tự tải lần build đầu. MapLibre13.8.0 dùng biến thể OpenGL ES, cần GLES3. APK sideload cho TX8 vẫn giữ min26/target29; không phải cấu hình phát hành Google Play.

```powershell
./source/build.ps1 -SdkRoot "$env:LOCALAPPDATA/Android/Sdk" -JdkRoot 'C:/Program Files/Java/jdk-17'
```

APK được tạo ở thư mục gốc. Build đầu tiên tự tạo khóa phát triển trong `source/.build/`; khóa và APK không được đưa vào Git. Muốn cài cập nhật bản đã có, giữ đúng khóa cũ tại `source/.build/tx8-development.keystore`; `-BuildRoot` chỉ chọn nơi sao chép jar phục vụ fixture.

```powershell
./Start-Navigation-ADB.ps1 -Serial <serial-Android-10>
```

Script tùy chọn này chỉ cần cho media companion cũ; bản đồ MapLibre không dùng script. Script cài APK và khởi động companion bằng ADB shell UID2000. Không cần root và không tự đổi launcher mặc định trên xe. Companion cần khởi động lại sau khi Android reboot; CAN/OBD dùng dịch vụ riêng trong app. Các ứng dụng ngoài phải được cài riêng từ nguồn chính thức.

## Kiểm tra

```powershell
./source/tests/Test-Core.ps1 -BuildDirectory ./source/.test-build
./source/tests/Test-CanBinder.ps1 -Serial <serial-Android> -BuildDirectory ./source/.binder-test-build
```

Bộ core có 121 kiểm tra, gồm 60 kiểm tra TX8; Binder có 49 kiểm tra và state có 33 kiểm tra trên Android với fixture cục bộ. Đây không phải phép thử xe thật. Chi tiết kết quả và giới hạn trong [Kiem-tra.txt](Kiem-tra.txt).

## Kiểm tra firmware trực tiếp trên xe

[TX8 CAN Diagnostics](source/tools/headunit-check/README.md) thay thế Texpad Check. Cài APK trực tiếp trên màn hình để xuất thông số phần cứng, firmware FYT/SYU và bản tin CAN mà MainServer cung cấp. Báo cáo ZIP phân biệt giá trị có sẵn, bản tin quan sát và mốc thao tác trên xe.

## Chuẩn bị firmware TX8

Đã nhận APK hệ thống và Launcher34 gốc TX8 ngày 11/12/2026; Launcher10 không dùng để đối chiếu. [Kết quả phân tích tĩnh](docs/TX8-APK-analysis-2026-12-11.txt) xác nhận FYT6315/API29, IPC CAN, các mã cửa/TPMS và nguồn ACC. Profile CAN đang chọn, dữ liệu thực và mapping bốn chỉ số động cơ vẫn chưa xác nhận. `Export-TX8-Firmware.ps1 -Serial <serial-TX8> -AdbPath <adb.exe>` sao chép APK gốc của decoder, MainServer và Car UI/Settings, gồm các split APK. Kết quả trong `.local/TX8-Firmware`, kèm phiên bản, SHA256 và báo cáo thiếu/lỗi; không lấy dữ liệu ứng dụng hay đổi cấu hình xe. Hướng dẫn: [TX8-Firmware-README.txt](TX8-Firmware-README.txt). Không đưa APK hệ thống lên kho công khai.

## Mã nguồn

| Thư mục | Nội dung |
| --- | --- |
| `source/java/vn/tx8/home` | Home, giao diện xe, điều khiển media |
| `source/java/vn/tx8/map` | MapLibre, GPS, tìm kiếm/điểm lưu, tuyến và hướng dẫn trực quan |
| `source/java/vn/tx8/embed` | Khung media Android native qua companion tùy chọn |
| `source/java/vn/tx8/bridge` | ADB companion giới hạn ứng dụng/client UID |
| `source/java/vn/tx8/vehicle` | Dịch vụ CAN/OBD, cài đặt và trang thông số |
| `source/java/vn/tx8/vehicle/core` | Giải mã ELM327, profile CAN, quản lý số đo |
| `source/tests` | Kiểm tra giao thức và Binder |

Hướng dẫn sử dụng: [Huong-dan.txt](Huong-dan.txt). Phạm vi CAN/OBD và tham chiếu giao thức: [CAN-va-OBD.txt](CAN-va-OBD.txt). Nguồn tài nguyên và ghi chú hình xe: [ASSETS.txt](source/ASSETS.txt). Bộ xoay dùng ảnh CGI theo góc, không có mesh GLB/CAD; góc hiển thị là bước danh nghĩa của bộ ảnh. MG và tên/biểu tượng các ứng dụng thuộc chủ sở hữu tương ứng; dự án không đại diện cho các hãng đó.

Kết nối WYN: [cách bật, phạm vi hỗ trợ và kết quả kiểm thử](docs/WYN-integration.md). Chạm ô cảnh báo > Kết nối dữ liệu vào ô Home, sau đó bật “MG Home — kết nối WYN” trong Trợ năng Android. Cần giữ bong bóng WYN đang hiển thị; bản 2.4.0/code110 với giao diện Nhỏ đã được đối chiếu trực tiếp.

Cài trực tiếp: [MG-Home.apk](MG-Home.apk) · [Hướng dẫn cài](HUONG-DAN-CAI.txt) · [SHA256](SHA256SUMS.txt). Chỉ cần copy APK lên màn hình xe để cài. Bản đồ chạy độc lập ngay sau cài. Chỉ nhúng YouTube/Music và điều khiển hai trình phát này còn dùng companion tùy chọn. Lịch sử0.7.3 nằm trong [releases](releases/0.7.3/README.md). Ảnh giao diện nằm trong [Screenshots](Screenshots); cấu hình và script máy ảo trong [lab](lab/README.md).
