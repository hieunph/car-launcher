# WYN: kết quả khảo sát tích hợp

Kiểm tra ngày 10/12/2026 với **WYN 2.4.0, versionCode 110**, cài từ Google Play trên Android 10 x86_64. Phân tích bản sao APK ở thư mục làm việc; chưa sửa, ký lại hoặc thay APK WYN đang cài. Không đưa APK, mã decompile, dữ liệu biển báo hoặc thông tin tài khoản vào kho này.

## Đã chạy được

Bong bóng WYN thật đã xuất hiện trên MG Home khi YouTube Music hiển thị trong khung launcher, rồi tiếp tục xuất hiện khi đổi sang Google Maps. Android xác nhận `OverlayService` và dịch vụ vị trí của WYN đang chạy foreground; cửa sổ thuộc WYN, loại `APPLICATION_OVERLAY` trên display0.

Đây là cách dùng cảnh báo của WYN song song với launcher. **Bong bóng chưa phải dữ liệu trong `SpeedWarningCard` của MG Home.** Ô do launcher vẽ vẫn ghi “Chưa kết nối”. Các số 0/50 quan sát trong WYN không chứng minh tốc độ hoặc biển báo đúng ngoài đường; chưa thử hành trình/GPS thực tế.

Theo [hướng dẫn của WYN](https://www.wynauto.com/en/news/bong-bong-giao-thong), bong bóng Android miễn phí và cần quyền hiển thị trên ứng dụng khác. Trên bản thử, “Tự động popup” đã bật và quyền này đã được cấp sẵn. Khi đóng màn hình chính WYN bằng nút Home, bong bóng xuất hiện. Không cần giữ màn hình chính có banner của WYN bên trong Home.

WYN vẫn quản lý quảng cáo: đã thấy banner trong màn hình chính và vùng quảng cáo/tải nội dung ở bong bóng. Chưa thay đổi quảng cáo hoặc các tính năng có khóa trong WYN.

## Những gì APK cho biết

| Thành phần | Kết quả |
| --- | --- |
| Android AppWidget | Không có provider trong bản đã cài; không thể bind như widget Android tiêu chuẩn |
| OverlayService | Có, `exported=false`; launcher không thể gọi trực tiếp như API công khai |
| WynCarAppService | Có, exported, nhóm NAVIGATION, Car App API tối thiểu 7 |
| Xác thực host Android Auto | Bản release kiểm tra host và danh sách chứng thư/package cho phép; exported không có nghĩa launcher được nhận dữ liệu |
| Kênh Flutter `wyn/car` | Có luồng trạng thái nội bộ với tốc độ, giới hạn, vượt tốc, thông tin GPS/đường và biển báo |
| Broadcast/API widget công khai | Chưa tìm thấy trong manifest và phần bridge đã khảo sát |

Các trường đã xác định trong bộ xử lý trạng thái gồm `speedKmh`, `limitKmh`, `overSpeeding`, `fixSpeed`, `roadName`; còn có dữ liệu biển báo và trạng thái quyền sử dụng. Đây là **MethodChannel nội bộ trong tiến trình WYN**, không phải URL hoặc Binder API mà launcher hiện có thể gọi. Chưa xác nhận thời điểm kênh phát dữ liệu khi không có phiên Android Auto.

## Hướng thực hiện

1. **Dùng được hiện tại:** chạy WYN nền và dùng bong bóng chính thức trên Home/Maps/Music. Điều chỉnh vị trí/kích thước trong khả năng WYN cho phép. Cần kiểm tra lại trên TX8 thật.
2. **Widget đúng giao diện MG Home:** cần một cầu nối đưa trạng thái thật sang launcher, ưu tiên giao tiếp được WYN hỗ trợ. Receiver chỉ nhận bên tin cậy, có thời điểm đo, trạng thái GPS và xóa dữ liệu quá hạn. Quyền sử dụng/tính năng của WYN được giữ nguyên.
3. **Thử sửa APK nếu cần cầu nối riêng:** điểm khảo sát phù hợp là bộ xử lý trạng thái native nhận `wyn/car`, thay vì viết lại engine/bóc cơ sở dữ liệu biển báo. Cần thử trong môi trường tách biệt: xác nhận sự kiện thực sự phát, thêm kênh IPC giới hạn MG Home, build/ký và kiểm tra khởi động, vị trí, đăng nhập, cập nhật. Đây mới là phương án kỹ thuật, chưa có APK chỉnh sửa đã kiểm chứng.

Ký lại làm đổi chứng thư APK và không cài cập nhật đè được lên bản gốc có chữ ký khác. App có mã đọc chứng thư ký của chính nó; tác động của việc ký lại đến dịch vụ WYN chưa được xác nhận. Bản Play là split APK nên cần xử lý cả bộ split cùng chữ ký. Không gỡ bản đang dùng hoặc xóa dữ liệu để thử.

Không nên coi việc nhìn thấy `speedKmh` trong mã là đã tích hợp thành công. Điều kiện hoàn tất widget là nhận bản tin thật trong lúc WYN chạy, đối chiếu thay đổi, thử mất GPS/mất tiến trình và thử trên TX8.

## Tham chiếu

- [WYN trên Google Play](https://play.google.com/store/apps/details?id=com.wynauto.wyn)
- [Bong bóng giao thông WYN](https://www.wynauto.com/en/news/bong-bong-giao-thong)
- [Android CarAppService và kiểm tra host](https://developer.android.com/reference/androidx/car/app/CarAppService)

`Inspect-WYN.ps1 -Serial <ADB>` kiểm tra lại phiên bản, quyền overlay, provider widget và dịch vụ đang chạy, không thay cài đặt.
