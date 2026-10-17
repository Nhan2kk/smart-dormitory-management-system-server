# Trang chủ sinh viên: nguồn lưu trú và ngày hết hạn

Ngày kiểm tra: 17/10/2026. Phạm vi: web và mã nguồn server, không truy cập DB thật.

## 1. Phòng A101 / A102

Trước khi sửa, `StudentDashboardPage.tsx` lấy khối lưu trú từ
`MOCK_STUDENT_DASHBOARD_RESIDENCE`: phòng A101, giường A101-01. Đây là dữ liệu cố định,
không phải kết quả của API hồ sơ lưu trú. Vì vậy không thể dùng giá trị A101 trên trang chủ cũ
để kết luận hai bảng trong DB bị lệch.

Sau khi sửa, `useCurrentResidency` gọi API hồ sơ lưu trú hiện tại
`/student/residency-records`, dùng chung nguồn với màn hồ sơ lưu trú. API lấy hồ sơ của sinh viên
đăng nhập mới nhất theo `effectiveDate`; nếu hồ sơ mới nhất là CHECKOUT thì trả 404 và web hiện
chưa có nơi ở. Web hiển thị phòng, giường, tầng và hạn từ phản hồi này; không quay về dữ liệu mock.

`/student/room-utilities/mine` xác định phòng qua các thành viên của phòng.
`RoomUtilityDirectory.members` lấy `bed.studentId` trên những giường có trạng thái OCCUPIED,
loại giường RESERVED/AVAILABLE và loại trùng sinh viên. Trưởng phòng lấy từ tài khoản điện nước
của phòng, không phải từ hồ sơ lưu trú.

Đối với vị trí đang chiếm dụng để thu điện nước, beds là nguồn vận hành. Hồ sơ lưu trú là nguồn
về lịch sử và thời hạn ở. Các luồng duyệt đăng ký (`recordNewStay`), hoàn tất chuyển phòng
(`recordRoomTransfer`) và trả phòng (`recordCheckout`) cập nhật cả hai trong giao dịch nghiệp vụ.
Không cần đổi cách tính thành viên hoặc sửa dữ liệu để chữa giá trị mock trên web.

Theo phản hồi API được người dùng cung cấp, A102 là phòng đang được API điện nước ghi nhận.
Chưa đọc DB hoặc API có đăng nhập trong lần kiểm tra này nên chưa thể xác nhận hồ sơ lưu trú
thật hiện cũng là A102. Sau khi cập nhật web, nếu hai API thật còn lệch thì cần đối chiếu riêng
hồ sơ mới nhất và giường OCCUPIED; không tự sửa DB dựa trên ảnh trang chủ cũ.

## 2. Ngày hết hạn và số ngày còn lại

Mock cũ ghi cứng `remainingDays: 38`. Nguyên nhân không phải đồng hồ hệ thống bị cố định.
Web hiện lấy `expectedEndDate` từ hồ sơ, dùng `daysUntil` tính chênh lệch ngày lịch theo
`Asia/Ho_Chi_Minh` so với thời điểm thật khi render. Số âm hiển thị nhãn đã quá hạn và màu cảnh báo.
Ngày 10/03/2026 so với ngày 17/10/2026 là quá hạn 221 ngày. Khi không có hạn thì hiển thị dấu —.

Hạn dự kiến phía server tính từ ngày thanh toán và thời hạn đăng ký (6 tháng/1 năm), có phương án
lấy ngày duyệt khi thiếu ngày thanh toán. Chuyển phòng kế thừa hạn hiện có, không gia hạn lại.

## 3. Kiểm thử

- Web: `npm test` kiểm tra tương lai, quá hạn 221 ngày, cùng ngày, ranh giới UTC/VN,
  dữ liệu trống/sai và thời điểm thật mặc định.
- Server: `ResidencyRecordServiceTests` kiểm tra phòng/giường sau chuyển và hồ sơ CHECKOUT
  không còn được coi là nơi ở hiện tại; giữ các test về cách tính/kế thừa hạn.
- Server: `RoomUtilityDirectoryTests` kiểm tra chỉ giường OCCUPIED có sinh viên mới là thành viên.
- Test server dùng repository Mockito, không nạp Spring hoặc `.env`, không kết nối Supabase.

Kết quả chạy ngày 17/10/2026: 6/6 test web và 8/8 test server liên quan đều đạt.
Web build thành công; lint các phần đã sửa đạt. Mockito chạy với Byte Buddy Java agent chỉ định
sẵn ở dòng lệnh để tránh cơ chế tự gắn agent bị chờ trong môi trường hiện tại.

Không có API tổng hợp trang chủ riêng được thêm vào. Trong phần tiếp nối ngày 17/10/2026,
dashboard đã bỏ toàn bộ mock và nối các API nghiệp vụ thật (profile, công nợ, thông báo và điện nước).
Server có thêm POST `/student/profile` và POST `/student/residency-records`, giữ GET cũ tương thích
client đang deploy. Web mới gọi POST. Không cần migration. Chi tiết nằm trong tài liệu web
`docs/STUDENT_DASHBOARD_API.md`. Chưa kiểm tra trực tiếp bằng phiên đăng nhập trên deploy.
