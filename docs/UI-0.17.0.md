# Bản đồ MG Home 0.17.0

Mở **Cài đặt → Bản đồ trên Home → Cài đặt bản đồ**. Các mục cũng có trong menu trên thẻ điểm đến.

## Chỉ dẫn tại nút giao

Khi nguồn định tuyến có thông tin làn, màn hình cho biết làn nên đi, đếm từ trái sang phải theo chiều xe chạy. Chỉ dẫn cũng hiển thị số lối ra cao tốc, tên trên biển chỉ đường và thứ tự lối ra vòng xuyến nếu nguồn có dữ liệu. Khi hai thao tác cách nhau tối đa 150 m, màn hình báo trước thao tác thứ hai lúc sắp tới thao tác đầu.

## Tùy chọn tuyến

**Tùy chọn tuyến** có hai lựa chọn tránh đường thu phí và tránh cao tốc. App gửi lựa chọn đến Valhalla, áp dụng khi xem tuyến, tính lại tuyến và so sánh đường ghé. Chế độ thông thường dùng OSRM. Nếu mạng đường không nối được hai điểm theo lựa chọn, app báo không tìm được tuyến để người lái đổi điểm hoặc tùy chọn. Tuyến khác hiển thị chênh lệch thời gian và quãng đường so với tuyến đầu tiên.

## Dùng bản đồ khi mất mạng

Trong **Bản đồ ngoại tuyến**, chọn vùng quanh tâm bản đồ hoặc vùng bao tuyến đã tính. Mỗi vùng tải theo giao diện sáng hoặc tối tại thời điểm tạo. Có thể mở, tải tiếp hoặc xóa vùng trong danh sách. Các tuyến dài cần tải từng vùng. GPS và chỉ dẫn của tuyến đang chạy tiếp tục khi mất mạng. Tìm địa chỉ và tính tuyến mới cần Internet.

Các lượt tải do người dùng bắt đầu. App giới hạn số ô, dung lượng và số kết nối theo điều kiện của OpenFreeMap. [Điều khoản OpenFreeMap](https://openfreemap.org/tos/)

## Giao thông trực tiếp

Mở **Giao thông trực tiếp → API key**, nhập khóa TomTom Orbis có quyền truy cập Traffic Flow và Traffic Incidents, rồi chọn **Kiểm tra và bật**. Xem lưu lượng và ký hiệu sự cố hoặc đường đóng khi phóng to. Màu xanh biểu thị lưu thông tốt, vàng và đỏ biểu thị lưu thông chậm. App gửi khóa bằng header đến TomTom. Lớp hiển thị cần Internet và ETA vẫn do máy chủ tính tuyến ước lượng theo đường đi.

TomTom công bố hỗ trợ dữ liệu lưu lượng và sự cố tại Việt Nam. Mức độ chi tiết phụ thuộc dữ liệu cung cấp tại mỗi nơi. [Phạm vi TomTom Orbis](https://docs.tomtom.com/traffic-api/documentation/tomtom-orbis-maps/v2/product-information/market-coverage)
