# TX8 CAN Diagnostics 2.0

Cài APK ngay trên TX8 và mở **TX8 CAN Diagnostics**. Bản 2.0 cập nhật Texpad Check cũ nếu đã cài. MG Home dùng package riêng.

1. Đỗ xe và giữ nguyên cấu hình hộp CAN đang hoạt động.
2. Chọn nhóm cần thử và bấm **Bắt đầu ghi**. Đợi dòng **Đang ghi bản tin CAN**.
3. Bấm **Đánh dấu thao tác** ngay trước mỗi thay đổi trên xe. Làm từng thao tác một, cách nhau vài giây. Ví dụ chỉnh nhiệt độ trái một nấc, chỉnh cấp quạt rồi mở/đóng một cửa. Giữ ứng dụng chẩn đoán trên màn hình trong lúc ghi.
4. Bấm **Dừng ghi** rồi **Lưu ZIP**. Trên Android 10 trở lên, tệp ở **Tải xuống → TX8-Diagnostics**. Dùng **Lưu sang…** để chọn USB hoặc một thư mục khác. Có thể lưu báo cáo dù MainServer không kết nối được.
5. Gửi lại ZIP kèm thứ tự thao tác. Mỗi lần ghi tự dừng sau ba phút. Xuất tệp trước khi đóng ứng dụng.

**firmware.txt** chứa độ phân giải, mật độ và mode màn hình, Android/API, cấu hình FYT, RAM, dung lượng, ABI, các package hệ thống liên quan, phiên bản, thành phần Android và chứng thư ký. **can-summary.json** ghi profile CAN, phạm vi quét, mã quan sát được và mốc thao tác. **can-events.jsonl** ghi từng callback với timestamp tương đối, module, mã update và payload. Cột phase tách callback từ kênh đăng ký giá trị hiện có khỏi các callback trong thời gian thử. Nhật ký chi tiết giới hạn khoảng bốn triệu ký tự. Sau giới hạn này, báo cáo vẫn cập nhật số lần nhận và giá trị cuối của từng mã. Mỗi mảng ghi tối đa 128 phần tử và kèm kích thước gốc nếu dài hơn.

Với MainServer FYT 26.0817 đã đối chiếu, công cụ quan sát khoảng mã 0–1199 của module CAN 7. Bản MainServer khác dùng phạm vi thăm dò giới hạn. Với họ RZC 273, công cụ xin thêm giá trị có sẵn 0–223. Module Main 0 được quan sát riêng cho một số tín hiệu MCU như ACC, nhiệt độ ngoài trời, camera lùi và tín hiệu phanh tay. Báo cáo ghi phạm vi thực tế và lỗi kết nối nếu có.

Công cụ sử dụng quyền của một ứng dụng Android thông thường. Các giá trị bị firmware giữ kín, thiết lập riêng của hộp CAN và khung CAN vật lý nằm ngoài phạm vi xuất. Giá trị có sẵn khi kết nối có thể là bộ đệm mặc định. Cần so khớp các bản tin thay đổi với thao tác thực tế trước khi dùng trong MG Home. Không có bản tin trong một lần thử chưa đủ để kết luận xe thiếu tính năng.

Ứng dụng không có quyền mạng, không đọc tài khoản hay vị trí Android, không gửi lệnh điều khiển và không đổi cấu hình. Dữ liệu số cần phân tích được lưu trong ZIP do người dùng chủ động xuất. Chuỗi callback ngoài phiên bản MCU/CAN box bị lược bỏ.

Build bằng Build.ps1 với JDK 17 và Android build-tools/platform 34. Package vn.tx8.firmwarecheck dùng khóa phát triển hiện tại để cập nhật Texpad Check.
