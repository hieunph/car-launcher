# Bộ xoay36 góc ·0.8.5

Bổ sung24 PNG bằng built-in image_gen, giữ nguyên12 góc gốc: bộ xoay tăng từ bước30° lên10° danh nghĩa. Không dùng ảnh lặp hoặc crossfade để tính thêm số góc. Đây vẫn là các ảnh CGI, chưa phải mesh3D với camera tự do; hình học/chi tiết giữa ảnh có thể sai khác nhỏ.

- Nhịp tự xoay tối thiểu100ms/góc; nếu ảnh chưa được vẽ thì chờ rồi mới chuyển bước, đủ36 bước mới dừng. Chờ quá2 giây thì dừng lượt xoay. Đây là nhịp đặt lịch, không phải số FPS đã đo trên TX8.
- Xoay chỉ cập nhật ảnh, chú thích và lựa chọn góc. Telemetry giữ nhịp một giây riêng.
- Một bộ giải mã ngoài luồng giao diện, một yêu cầu đang chờ có thể thay thế. Ưu tiên ảnh người dùng đang chọn, sau đó các góc lân cận theo hướng kéo. Cache tối đa20MiB; không giữ cả36 ảnh đã giải mã trong RAM.
-12 góc có sẵn dùng lại resource cũ trong APK, tránh đưa thêm12 PNG trùng vào bản cài.
- Kiểm tra toàn bộ PNG1536x1024: góc ảnh có alpha0, thân xe có bounds hợp lệ, SHA256 file không trùng. Bounds được dùng để căn tâm/mặt tiếp đất khi vẽ; không sửa pixel của tài nguyên.
- Giữ thu/phóng, chọn bốn hướng, mở rộng, chế độ giảm chuyển động, tab lốp và minh họa cửa/capo/cốp.

Prompt và ánh xạ resource: docs/vehicle-assets/dense-36-generation.json cùng dense-36-registration.json. Hình ảnh và biến thể gốc vẫn được giữ. Thông số CAN/ELM/WYN và lệnh điều khiển xe không thay đổi.

Căn khung thêm: dùng scale đồng nhất theo chiều cao thân xe và giữ mặt tiếp đất. Giữ nguyên tỉ lệ ngang/dọc trong mỗi ảnh, không kéo méo pixel. Kiểm tra matrix trên Android yêu cầu chiều cao thân xe giữa36 khung lệch dưới4%.

Kết quả bản chốt:96 kiểm tra tương tác Android đạt; lượt tự xoay ghi nhận36/36 khung riêng biệt qua OnDraw. Có kiểm tra chiều cao thân xe giữa36 matrix nằm trong4% và cache20MiB. Chưa đo FPS/trình bày khung trên TX8 thật.
