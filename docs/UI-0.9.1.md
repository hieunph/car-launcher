# MG Home0.9.1 · ưu tiên hoàn thiện UI

Khôi phục bộ xem bằng ảnh từ0.8.6. Dùng lại36 góc đã có, giữ thao tác kéo, thu/phóng, mở rộng và tự xoay một vòng. Nhãn hướng dẫn gọn lại thành “Chọn góc nhìn · Kéo trên xe để xoay”.

Giữ các cải tiến UI: Tổng quan có Capo/Cửa/Cốp/Lốp; bốn thông số ưu tiên xếp2×2; nhãn áp suất quanh bánh với kPa/bar/psi; ảnh minh họa cửa/capo/cốp tách riêng trạng thái CAN thật. Home, Maps, YouTube Music và WYN giữ luồng hiện tại.

Đã bỏ VehicleMesh, VehicleRenderer, GLB, trình tạo mô hình, bộ test mesh và yêu cầu OpenGL ES2 riêng. Build không còn đóng gói thư mục assets3D. Dọn gói mô hình/video/ảnh0.9.0, các thư mục thử mesh/sculpt và Blender portable được tải riêng cho thử nghiệm này. Giữ ảnh xe gốc và các ảnh360° đang dùng trong UI.

Ưu tiên phát triển tiếp là hoàn thiện bố cục và tương tác UI. Mô hình3D triển khai sau cùng.

VersionCode20 tăng so với bản3D code19 để cài cập nhật cùng khóa, không cần gỡ app hoặc xóa dữ liệu đăng nhập/cài đặt.

Kiểm tra trên máy ảo ngầm emulator-5582:118 tương tác Android đạt,36/36 góc được vẽ trong lượt tự xoay,25 chuyển đổi đơn vị đạt. Kiểm tra APK không chứa GLB/glTF/Blend và không còn yêu cầu GLES riêng. Máy ảo người dùng không bị thao tác.
