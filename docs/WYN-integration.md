# WYN trong ô cảnh báo Home

MG Home đọc thụ động tốc độ và biển giới hạn đang hiển thị trong bong bóng của WYN chính thức. Người dùng bật kết nối trong Home và cấp Trợ năng Android. Bản đối chiếu trực tiếp: WYN 2.4.0, versionCode 110, giao diện bong bóng Nhỏ, Android 10.

## Cách bật

1. Cài WYN từ [Google Play](https://play.google.com/store/apps/details?id=com.wynauto.wyn).
2. Trong WYN > Điều chỉnh > Bong bóng cảnh báo, cấp quyền hiển thị trên ứng dụng khác, bật Tự động popup và chọn giao diện Nhỏ. Cấp quyền vị trí theo hướng dẫn WYN.
3. Trong Home, chạm ô cảnh báo > Kết nối dữ liệu vào ô Home > Mở cài đặt. Bật **MG Home — kết nối WYN** trong Trợ năng Android.
4. Mở WYN, hoàn thành màn hình khởi động/quảng cáo, chờ dashboard sẵn sàng rồi nhấn Home. Nếu WYN không hiện lại bong bóng sau khi bị dừng, tắt/bật lại Tự động popup trong WYN. Bong bóng phải đang hiển thị để Home đọc được số liệu. Có thể di chuyển bong bóng bằng điều khiển của WYN.

Chạm ô Home để xem trạng thái hoặc tắt đọc. Các bước cấp quyền do người dùng thực hiện; launcher không tự bật quyền hay bấm trong WYN. [Hướng dẫn bong bóng của WYN](https://www.wynauto.com/en/news/bong-bong-giao-thong) mô tả cách dùng chính thức.

## Dữ liệu và giới hạn

- Ô cảnh báo chia rõ TỐC ĐỘ HIỆN TẠI (số lớn) và GIỚI HẠN TỐC ĐỘ (biển tròn + km/h). Vượt giới hạn thì số tốc độ hiện tại và dòng báo vượt đổi màu đỏ, kèm mức vượt. Tốc độ trong ô cảnh báo Home, trang xem xe 360° và trang tất cả thông số cũng lấy từ WYN; thiếu WYN hiển thị —. WYN tiếp tục quản lý cảnh báo âm thanh và ngưỡng riêng.
- Chỉ chấp nhận đúng cặp tốc độ/giới hạn; không đoán từ các số rời rạc. Bản 2.4.0/code110 dùng một nhãn Flutter gộp ba dòng: tốc độ, `km/h`, giới hạn. Bộ đọc này được khóa theo phiên bản, package và chứng thư WYN chính thức.
- Biển tiếp theo/khoảng cách có bộ xử lý nhãn tường minh nhưng **chưa xác minh luồng WYN thật cho các trường này**. Khi chưa đọc được vẫn hiển thị —; không suy ra camera hay khoảng cách từ ảnh.
- Mất bong bóng, ngắt dịch vụ, tắt đọc hoặc không đọc rõ sẽ xóa số liệu. Quan sát trong RAM hết hạn sau 5 giây nếu không được đọc lại. Không lưu lịch sử hành trình hoặc gửi dữ liệu ra mạng.
- Đây là thời điểm Home đọc giao diện, **không phải thời điểm GPS đo**. WYN có thể tiếp tục hiển thị số cũ khi mất GPS mà không cung cấp nhãn báo lỗi. Home không có trạng thái fix/thời điểm GPS đầy đủ để phát hiện trường hợp đó.
- Bong bóng phải hiển thị; thu nhỏ thành logo/đổi giao diện hoặc cập nhật WYN có thể làm bộ đọc ngừng nhận dữ liệu. Tài khoản, quảng cáo và quyền sử dụng tính năng vẫn do WYN quản lý.

## Cách triển khai

`WynAccessibilityService` chỉ nhận sự kiện package WYN; chỉ duyệt cửa sổ TYPE_SYSTEM nhỏ có root thuộc WYN, bỏ màn hình ứng dụng đầy đủ, trường nhập, mật khẩu và WebView. Không chụp màn hình, phát thao tác, nghe phím hay đọc tài khoản. Chỉ giữ số liệu trong `WynStore`; `SpeedWarningCard` và bảng kết nối đọc cùng nguồn.

APK WYN gốc được giữ nguyên chữ ký. Không gỡ, sửa, ký lại hay bỏ xác thực host Android Auto. Khảo sát bản 2.4.0 không tìm thấy AppWidget hoặc API/broadcast công khai phù hợp. `wyn/car` là MethodChannel nội bộ; `WynCarAppService` có xác thực host và không được dùng làm đường tắt lấy dữ liệu.

## Kiểm thử ngày 10/12/2026

Toàn bộ thử nghiệm cho phần này chạy trên `emulator-5582`, AVD riêng không cửa sổ, không sao chép tài khoản/dữ liệu cá nhân. Máy ảo người dùng `emulator-5580` được để nguyên để người dùng thử song song.

- Build APK và xác minh chữ ký v2/v3 thành công.
- 41 kiểm tra Java thuần qua `source/tests/Test-WynCore.ps1`: nhãn Việt/Anh, định dạng bong bóng thực đã quan sát, quảng cáo không liên quan, số mơ hồ, xung đột, số ngoài phạm vi, dữ liệu quá hạn và vòng đời phiên.
- APK WYN chính thức hiển thị 0 km/h và biển 50; **ô do Home vẽ** đồng thời hiển thị 0/50 khớp bong bóng. Đây là luồng liên ứng dụng thật, không phải dữ liệu mẫu đưa thẳng vào ô Home.
- Force-stop WYN trên máy ảo thử: bong bóng mất, ô Home trở về — và “Chưa thấy bong bóng WYN” trong lần kiểm tra sau 2 giây.
- GPS mô phỏng trên máy ảo ngầm: WYN hiển thị 72 km/h, Home nhận 72/50 và trạng thái vượt giới hạn; đổi GPS xuống 36 km/h thì bong bóng và Home cùng hiển thị 36/50. Khởi động lại WYN và bật lại popup cũng đã nhận lại dữ liệu. Chưa coi đây là xác nhận chạy xe thực tế; cảnh báo biển kế tiếp vẫn cần đối chiếu nguồn thật.
- Chưa kiểm tra TX8/MG HS thật, mất GPS ngoài đường hoặc độ chính xác cơ sở dữ liệu biển báo WYN. Bộ thử fixture không thay thế kiểm tra nguồn thật.

Tham chiếu Android: [AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService), [AccessibilityServiceInfo](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo).
