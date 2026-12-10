# Bộ xem xe 360° · 0.8.4

Bộ xem dùng 12 ảnh CGI ở các góc danh nghĩa 30°, căn tâm xe và mặt tiếp đất khi vẽ. Đây là bộ ảnh xoay, chưa phải mô hình GLB/CAD với camera tự do.

- Kéo ngang trên xe để xoay; quãng kéo tương ứng với chiều rộng khung xem. Kéo dọc không đổi góc. Vuốt nhanh có quán tính ngắn, tối đa bốn góc tiếp theo; chạm hoặc chọn góc để dừng.
- Chọn Đầu xe / Trái / Đuôi xe / Phải, hoặc dùng ‹ ›. Trình đọc màn hình có thao tác cuộn tới/lùi từng góc.
- Chụm hoặc tách hai ngón để thu/phóng trong khoảng 1–1,8 lần. Một ngón còn lại sau khi nhấc ngón kia không làm xe nhảy góc. Chạm hai lần đặt lại kích thước; nút tỷ lệ đổi nhanh giữa vừa khung và 1,5 lần.
- Mở rộng dành toàn bộ chiều ngang cho xe và tăng kích thước xem. Thu gọn khôi phục bảng thông số. Chuyển sang lốp hoặc cửa tự trở lại bố cục thông tin.
- Xoay 360° chạy đúng một vòng rồi dừng. Chạm, đổi tab, chọn góc, mất tiêu điểm hoặc đóng bảng đều dừng chuyển động. Trở lại bảng không tự chạy tiếp. Chế độ Giảm chuyển động tắt tự xoay và quán tính; thao tác đổi góc/thu phóng vẫn dùng được.
- Ảnh được giải mã ngoài luồng giao diện, nạp trước các góc lân cận với cache tối đa 20 MiB. Kết quả tải cũ không thay ảnh mới. Đóng bảng hủy công việc đang chờ và giải phóng cache.
- Chuyển ảnh cửa/capo/cốp có fade ngắn khi cho phép chuyển động. Các ảnh và phía bản lề giữ nguyên bộ đã kiểm tra; thao tác minh họa không điều khiển xe.

Nguồn dữ liệu CAN/ELM327 và WYN không thay đổi trong bản này. Các thông số xe thật vẫn cần nguồn hợp lệ, còn hạn; không lấy trạng thái minh họa làm dữ liệu xe.

Kiểm thử:54 kiểm tra tương tác Android trên máy ảo ngầm. Sau khi build/cài app cùng khóa, chạy `source/tests/orbit/Test-Orbit.ps1 -Serial <serial-may-test> -SdkRoot <Android-SDK>`. APK instrumentation chỉ dành cho máy test, không đóng gói vào launcher. Chưa thử hiệu năng trên TX8 thật.
