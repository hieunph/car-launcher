# Màn hình xe 0.8.6 · tham khảo Tesla, Xiaomi, Geely

Mục tiêu là xem nhanh tình trạng xe MG HS và mở đúng phần cần xem. Giữ bộ xoay 36 góc, cử chỉ kéo/thu phóng và chế độ mở rộng của 0.8.5.

## Tham khảo và phạm vi áp dụng

- [Tesla — Car Status](https://www.tesla.com/ownersmanual/modely/en_us/GUID-80B80D48-E3A9-4857-864B-F4CC9B56FD7E.html): hình xe gắn với trạng thái và thẻ thông tin. [Tài liệu TPMS](https://www.tesla.com/ownersmanual/modely/en_us/GUID-94F63B13-EA2C-45D9-83AB-5DCA6295D587.html) trình bày áp suất từng bánh, thời điểm đo và lựa chọn Bar/PSI. MG Home đặt bốn số quanh hình xe, bổ sung lựa chọn kPa/bar/psi. Ứng dụng chỉ biết **thời điểm nhận** bản tin CAN, không biết chính xác thời điểm cảm biến đo như trong mô tả Tesla.
- [Xiaomi — cấu hình chính thức](https://www.xiaomiev.com/xiaomi/car-config) liệt kê 3D车控. [Bài trải nghiệm SU7 Max của Xchuxing](https://m.xchuxing.com/article/117725) mô tả chạm bánh để xem áp suất trong giao diện xe. Đây là nguồn trải nghiệm thứ cấp cho thao tác cụ thể, không phải bảo đảm cho mọi đời SU7/firmware. MG Home giữ điểm chọn từng lốp, bổ sung giá trị và đường dẫn đến vị trí bánh trên hình.
- [Geely EX5 — trang chính thức](https://www.geely.com/en/Models/EX5) giới thiệu Flyme Auto. [Ghi chú OTA chính thức Geely Australia](https://a-ap.storyblok.com/f/3000753/x/e0d01fbb99/ota-update_ex5_jan-26.pdf) cho bản S1.2.0 có lối tắt cốp trong menu kéo xuống, dành cho bản Inspire được nêu trong tài liệu. MG Home áp dụng ý tưởng truy cập nhanh bằng bốn mục Capo/Cửa/Cốp/Lốp trên trang Tổng quan; không suy diễn tất cả xe Geely có cùng thao tác.

Không sao chép ảnh, biểu tượng hoặc tài nguyên giao diện của các hãng. Tài liệu trên không phải bằng chứng Tesla/Xiaomi/Geely dùng bộ xoay 36 ảnh như dự án này.

## Hành vi trong MG Home

- Capo/Cửa/Cốp mở trang xem theo trạng thái xe. Cửa ưu tiên cửa đang mở nếu có bản tin hợp lệ; nếu chưa có dữ liệu vẫn ghi rõ trạng thái chưa biết. Lối tắt không tự chuyển sang chế độ mở minh họa.
- Trạng thái mở hợp lệ được nhấn màu hổ phách. Không có dữ liệu vẫn là dấu —/thông báo chờ, không coi như đã đóng.
- Lối tắt Lốp mở bốn vị trí có số áp suất, chọn được trên hình xe hoặc thẻ tương ứng. Số đo và nguồn/hạn dữ liệu do TelemetryStore quản lý như trước.
- Đổi đơn vị kPa/bar/psi được lưu trong cài đặt launcher và áp dụng cả bảng Tất cả thông số xe. Kho telemetry luôn giữ kPa; 1 psi = 6,894757293168 kPa. Không đặt ngưỡng áp suất an toàn theo xe hãng khác.
- Bốn thông số ưu tiên vòng tua/nước làm mát/điện áp ECU/nhiên liệu hiển thị thành lưới 2×2. Nguồn và lý do chưa có số liệu vẫn hiện ngay dưới giá trị.
- Mở rộng ẩn thanh lối tắt để dành vùng xem xe; thu gọn trả lại thanh và bảng thông số. Chuyển tab/dừng/chạm/giảm chuyển động giữ hành vi cũ.
- Nút Mở minh họa/Đóng minh họa chỉ đổi ảnh. Ứng dụng không gửi lệnh cửa, capo, cốp hoặc khóa xe.

## Giới hạn

Chưa có ba APK hệ thống từ xe để xác nhận thêm mapping. CAN/ELM327 thật, độ trễ TPMS và độ mượt trên TX8 vẫn cần thử trên phần cứng. Không thêm số liệu EV, tầm hoạt động hoặc điều khiển phần cứng không có nguồn xác nhận. Bộ xoay vẫn là ảnh CGI, chưa có mesh GLB/CAD hoặc camera 3D tự do.
