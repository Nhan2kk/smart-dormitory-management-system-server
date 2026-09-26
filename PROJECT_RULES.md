# Quy chuẩn phát triển Backend Smart Dormitory Management System

Tài liệu này áp dụng cho mã nguồn trong `smart-dormitory-management-system-server`. Khi làm chức năng mới, giữ đúng hợp đồng API đang được frontend, IoT và AI sử dụng; cập nhật kế hoạch nghiệp vụ liên quan nếu luồng thay đổi.

## 1. Tổ chức mã nguồn

- Dùng Java, Spring Boot và cấu trúc hiện có dưới `src/main/java/fit/se/smartdormitorymanagementsystemserver`.
- `controller` nhận request, trả response và khai báo quyền. `service` xử lý nghiệp vụ và giao dịch. `repository` truy vấn dữ liệu. `models` ánh xạ JPA. `dto` định nghĩa hợp đồng API; không trả entity JPA trực tiếp.
- Đặt tên class, DTO, repository, phương thức và file theo đúng nghiệp vụ. Gom logic dùng lại vào service thay vì sao chép ở nhiều controller. Không đưa truy vấn database hoặc quyết định nghiệp vụ lớn vào controller.
- Khi thêm trường API, kiểm tra DTO request/response, service, model, frontend tương ứng và dữ liệu cũ. Không làm mất tương thích với client đang deploy nếu chưa có kế hoạch chuyển đổi.

## 2. API và phân quyền

- **Tất cả API do dự án BE định nghĩa phải sử dụng HTTP `POST`**, kể cả tìm kiếm, danh sách, xem chi tiết, tạo, cập nhật, hủy, endpoint nội bộ và callback/webhook. API mới không khai báo `GET`, `PUT`, `PATCH` hoặc `DELETE`. Dữ liệu lọc và mã đối tượng truyền bằng request body hoặc path theo hợp đồng API; không dựa vào HTTP method để quyết định quyền.
- BE hiện còn API cũ dùng method khác `POST`. Khi sửa hoặc chuyển các API này, đổi đồng bộ controller, frontend, IoT/AI và tài liệu; chỉ bỏ method cũ sau khi các client đang deploy đã chuyển sang endpoint `POST`. Ghi rõ đường dẫn, request, response, mã lỗi và quyền trước khi nối client.
- `/management/**` chỉ cho `ADMIN` hoặc `EMPLOYEE` ở `SecurityConfig`; từng API vẫn phải có `@PreAuthorize` theo quyền nghiệp vụ. ADMIN được quản trị; EMPLOYEE chỉ được thao tác khi có authority tương ứng. Sinh viên không được truy cập API quản lý dù tự gắn authority trong payload.
- API quản lý đợt đăng ký yêu cầu `ADMIN` hoặc `EMPLOYEE` có `dot_dang_ky.quan_ly`. API sinh viên yêu cầu `STUDENT` cùng quyền nghiệp vụ phù hợp; truy vấn và cập nhật dữ liệu cá nhân phải xác định sinh viên từ access token, không tin `studentId` do client tự khai.
- Thêm quyền mới qua `PermissionCodes` và `PermissionCatalog`, kiểm tra cách JWT tạo authorities, đồng bộ route/menu frontend và kiểm thử trường hợp có quyền, thiếu quyền, sai role. Ẩn nút ở frontend chỉ hỗ trợ trải nghiệm; backend luôn kiểm tra lại.
- Không mở `permitAll` cho API nghiệp vụ mới. Endpoint nội bộ, webhook hoặc thiết bị phải xác thực theo cơ chế riêng và chỉ tin dữ liệu sau khi kiểm chứng nguồn gửi.

## 3. Dữ liệu và giao dịch

- Dùng PostgreSQL/JPA theo cấu hình môi trường. `JPA_DDL_AUTO=update` có thể tạo bảng/cột mới từ entity; `validate` chỉ kiểm tra schema và sẽ không tự tạo bảng. Không dùng `create` hoặc `create-drop` với database có dữ liệu cần giữ.
- Thay đổi schema phải giữ dữ liệu lịch sử. Khi `update` không xử lý được ràng buộc, chuyển kiểu hoặc backfill, viết migration có thể kiểm tra và chạy có kiểm soát. Không tạo script song song chỉ để lặp lại bảng Hibernate đã tạo từ entity.
- Đặt giao dịch ở service. Với giữ giường, chỉ tiêu và thanh toán, dùng khóa hoặc cập nhật có điều kiện để tránh hai request cùng lấy chỗ cuối. Kiểm tra quyền, trạng thái, thời hạn và tính hợp lệ lại tại thời điểm ghi DB.
- Trạng thái đợt đăng ký tính theo thời gian máy chủ; lưu UTC/offset và hiển thị theo `Asia/Ho_Chi_Minh`. Tạo đợt hợp lệ là có hiệu lực ngay; không thêm nháp hoặc bước công bố nếu nghiệp vụ chưa đổi.
- Không xóa lịch sử đăng ký, tiền và sự kiện đối soát chỉ vì một đợt kết thúc. Các thay đổi quan trọng cần ghi audit sau khi giao dịch thành công.

## 4. Thanh toán, tác vụ nền và sự kiện

- Client không được tự xác nhận đã thanh toán. Chỉ cập nhật đơn sau khi BE xác thực callback/webhook SePay, đối chiếu mã đơn, số tiền và xử lý idempotency. Giữ riêng cấu hình bí mật trong môi trường deploy.
- Tác vụ thu hồi đơn quá hạn phải an toàn khi chạy lặp hoặc chạy đồng thời với callback thanh toán; chỉ nhả đúng giường mà đơn đó còn giữ.
- WebSocket chỉ thông báo sau khi giao dịch DB commit. API/DB là nguồn trạng thái chuẩn; khi mở lại trang hoặc nối lại socket, client tải snapshot từ API. Kênh cá nhân phải kiểm tra quyền người nhận.

## 5. Cấu hình, kiểm thử và bàn giao

- Không commit `.env`, token, mật khẩu, khóa ký hoặc dữ liệu cá nhân thật. `.env.example` chỉ chứa tên biến và giá trị mẫu an toàn.
- Trước khi chạy test tích hợp, kiểm tra DB test đã tách biệt khỏi Supabase/deploy. Không chạy `@SpringBootTest` với `.env` trỏ tới database thật vì quá trình khởi động có thể ghi dữ liệu hoặc kiểm tra/thay đổi schema.
- Biên dịch bằng `./mvnw -DskipTests compile` (Windows: `.\mvnw.cmd -DskipTests compile`). Chạy test nghiệp vụ trên database test riêng; kiểm tra ít nhất quyền truy cập, validation, ranh giới thời gian, giao dịch cạnh tranh và kết quả khi request lặp ở các luồng quan trọng.
- Trước khi commit, xem `git diff` và `git status`; chỉ stage file thuộc phần việc đó. Cập nhật kế hoạch triển khai khi phạm vi, trạng thái hoặc thứ tự các pha thay đổi.
