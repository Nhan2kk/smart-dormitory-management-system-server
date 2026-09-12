# Phân quyền hệ thống

## Mô hình

Hệ thống sử dụng RBAC kết hợp quyền chức năng và phạm vi dữ liệu:

- `ADMIN`: toàn quyền; Backend cấp authority đặc biệt `*`. Quyền này không được lưu thành các dòng cấu hình và không thể bị thu hồi.
- `EMPLOYEE`: quyền role trong `role_permissions` là phạm vi tối đa. Admin có thể cấu hình một tập con quyền riêng cho từng nhân viên trong `user_permissions`; nhân viên chưa được cấu hình riêng sẽ dùng quyền mặc định của role.
- `STUDENT`: nhận danh sách quyền động từ `role_permissions`, nhưng chỉ được cấp tập quyền an toàn dành cho cổng sinh viên. API `/student/**` đồng thời kiểm tra role, quyền chức năng và ownership dữ liệu.

Tên hiển thị quyền dùng tiếng Việt, còn mã quyền ổn định dùng dạng `ten_chuc_nang.hanh_dong`, ví dụ `sinh_vien.xem`, `dang_ky.xu_ly`, `co_so_vat_chat.quan_ly`.

## Ma trận API chính

| Nhóm API | Quyền nhân viên |
| --- | --- |
| `/management/students/**` | `sinh_vien.xem` |
| `/management/buildings/**`, `/management/floors/**`, `/management/rooms/**` | `co_so_vat_chat.xem` hoặc `co_so_vat_chat.quan_ly` |
| `/management/assets/**` | `tai_san.xem` hoặc `tai_san.quan_ly` |
| `/management/residency-records/**` | `ho_so_cu_tru.xem` |
| `/management/registrations/**` | `dang_ky.xem` hoặc `dang_ky.xu_ly` |
| `/management/room-transfer-requests/**` | `chuyen_phong.xem` hoặc `chuyen_phong.xu_ly` |
| `/management/room-checkout-requests/**` | `tra_phong.xem` hoặc `tra_phong.xu_ly` |
| `/management/maintenance-requests/**` | `bao_tri.xem` hoặc `bao_tri.xu_ly` |
| `/management/announcements/**`, `/management/notifications/**` | `thong_bao.quan_ly` hoặc `thong_bao.gui` |
| `/management/regulations/**` | `noi_quy.xem` hoặc `noi_quy.quan_ly` |
| `/management/access-control/**`, `/management/employees/**` | chỉ `ADMIN` |
| `POST /management/access-control/users/students/search` | Admin xem tài khoản sinh viên |
| `POST /management/access-control/users/employees/search` | Admin xem tài khoản quản trị viên và nhân viên |
| `PUT /management/access-control/users/{id}/permissions` | Admin cấp quyền riêng cho từng nhân viên; Backend chỉ chấp nhận tập con quyền của role `EMPLOYEE` |
| `/student/**` | `STUDENT`, đúng quyền chức năng và dữ liệu chính chủ |
| `/notifications/**`, `POST /attachments` | mọi tài khoản đã xác thực; service giới hạn theo người dùng hiện tại |

Khi Admin và Nhân viên có cùng nghiệp vụ và cùng phạm vi dữ liệu, hai role dùng chung một endpoint. Khi Sinh viên chỉ được thao tác dữ liệu chính chủ, API được tách sang `/student/**`. Không dùng segment `/me`; endpoint phiên đăng nhập là `POST /auth/session`.

Admin được cập nhật quyền cho cả `EMPLOYEE` và `STUDENT` ở cấp vai trò. Quyền `phan_quyen.quan_ly` không thể cấp cho hai role này; riêng `STUDENT` chỉ nhận các quyền nằm trong `STUDENT_ASSIGNABLE_CODES`. Không cấp, gỡ hoặc đổi vai trò riêng cho từng sinh viên; tại danh sách sinh viên, Admin chỉ được khóa hoặc mở khóa tài khoản.

Đối với từng `EMPLOYEE`, Admin có thể mở popup phân quyền từ cột thao tác và chọn một tập con trong quyền của role Nhân viên. Backend không chấp nhận quyền nằm ngoài phạm vi role. Bản cấu hình riêng vẫn được ghi nhận ngay cả khi chọn 0 quyền, nhờ bảng `user_permission_configurations`; vì vậy 0 quyền khác với trạng thái chưa cấu hình và kế thừa quyền role. Thay đổi quyền có hiệu lực từ request kế tiếp vì Backend nạp lại quyền từ cơ sở dữ liệu khi xác thực access token.

## Audit log MongoDB

Các thay đổi cấu hình quyền, role tài khoản, trạng thái tài khoản và các nghiệp vụ quan trọng được ghi bằng document `AuditLog` vào collection MongoDB `audit_logs`. Phạm vi nghiệp vụ hiện gồm:

- đăng ký KTX: tạo, thanh toán, hủy, duyệt, từ chối và hết hạn;
- thông báo: tạo, cập nhật, gửi trực tiếp, lên lịch, phát hành, hủy và khôi phục phát hành;
- thanh toán hóa đơn;
- phân quyền role, phân quyền riêng cho nhân viên và quản lý trạng thái tài khoản.

Document lưu:

- `category`, `action`, `description`, `outcome`;
- ID, tài khoản, tên và role của người thao tác;
- `targetType`, `targetId`, `targetName`;
- dữ liệu trước và sau thay đổi ở dạng BSON có cấu trúc;
- request ID, HTTP method, endpoint, IP và user-agent;
- metadata mở rộng, phiên bản schema và thời gian UTC;
- index đơn và index ghép cho các hướng truy vấn audit phổ biến.

API `POST /management/audit-logs/search` trả tối đa 100 bản ghi mới nhất. Admin luôn truy cập được; Nhân viên chỉ truy cập khi được cấp quyền `nhat_ky_he_thong.xem`.

Đối với nghiệp vụ PostgreSQL, bản ghi MongoDB được tạo trong callback `afterCommit`, vì vậy giao dịch bị rollback sẽ không sinh AuditLog có kết quả `SUCCESS`. AuditLog chỉ lưu metadata cần truy vết và không lưu mật khẩu, access token, OTP, số thẻ hoặc nội dung thông báo đầy đủ.

## Triển khai cơ sở dữ liệu

- MongoDB dùng biến `MONGODB_URI`; Spring tự tạo index vì `spring.data.mongodb.auto-index-creation=true`.
- Môi trường production dùng Hibernate `validate`, vì vậy phải chạy `src/main/resources/database/rbac_schema.sql` trên PostgreSQL trước khi phát hành phiên bản này. Migration tạo `role_permissions`, `user_permission_configurations`, `user_permissions` và các index liên quan.
