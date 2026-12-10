# MG Home 0.8.0 · giao diện

Thiết kế Android native cho màn hình ngang TX8. Đây là giao diện MG Home riêng, tham khảo cách tổ chức thông tin của các hãng xe, giữ logo MG và ảnh MG HS đã có.

## Tham khảo

- [Mercedes-Benz MBUX Hyperscreen / Zero Layer](https://group.mercedes-benz.com/technology/digitalisation/connectivity/mbux-hyperscreen.html): đưa tác vụ thường dùng lên Home, giảm đi sâu vào menu.
- [BMW Panoramic iDrive](https://www.bmwgroup.com/en/company/neue-klasse/details-bmw-panoramic-idrive.html): phân cấp thông tin rõ, đặt thông tin cần nhìn nhanh ở vị trí dễ nhận biết.
- [Volvo Car UX](https://www.volvocars.com/en-ca/support/topic/f2d15ef7057c40c8a570b75a2a091698/8741effb17074806a48cfde799138c45/90f1c3ec825d40e2972138fcfa916dd6/47d2c97fd33effd3c0a8cc3718c999b7-5afcb264b7d81978c0a8b05d49c8ad97-40f6089ea3342c89c0a8b07011ade3d0/): Home đơn giản hơn, vùng thao tác lớn và bản đồ/media/điện thoại dễ truy cập.

## Thay đổi

- Thanh thông tin chung phía trên: logo, MG HS, ngày và giờ. Giữ cụm tốc độ đã bỏ khỏi hình xe.
- Thẻ xe có nền chuyển sắc nhẹ, lối vào màn hình 360° và bốn ô TPMS gọn hơn. Thông số chưa có dữ liệu vẫn hiện —.
- Khung ứng dụng có tên ứng dụng và nút chọn trực tiếp Google Maps, Waze, YouTube Music hoặc YouTube. Các ứng dụng khác mở qua mục Ứng dụng ở dock.
- Dock dùng biểu tượng nét đồng nhất và chỉ báo lựa chọn rõ. Cỡ chữ nhãn lớn hơn trước.
- Ô WYN tăng cỡ số, giữ riêng tốc độ hiện tại và giới hạn. Biển kế tiếp chỉ chiếm chỗ khi có dữ liệu; nguồn đọc WYN không thay đổi.
- Media có ảnh bìa lớn hơn, trạng thái trống hướng dẫn mở ứng dụng. Thanh tiến độ chỉ hiện khi có thời lượng; nút điều khiển vẫn dựa trên trạng thái trình phát thật.
- Hai bảng màu sáng/tối dùng chung token; nền tối chuyển sang graphite xanh. Animation xuất hiện ngắn hơn, có tùy chọn giảm chuyển động.

## Phạm vi

Google Maps/Waze/YouTube/WYN vẫn vẽ giao diện riêng của chúng. MG Home không đổi quảng cáo, màn hình đăng nhập hoặc yêu cầu cập nhật của ứng dụng ngoài. Bong bóng WYN vẫn phải hoạt động để bộ đọc hiện tại có dữ liệu. Chưa xác minh độ mượt trên TX8 thật.

Bản ứng dụng: versionCode 12, versionName 0.8.0-ui. Script build/companion hiện vẫn dùng tên tệp APK nội bộ MG-Home-v0.7.3.apk để tương thích script cũ; bản bàn giao được đặt tên MG-Home-v0.8.0.apk.
