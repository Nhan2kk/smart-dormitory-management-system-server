# Phân quyền hệ thống

## Mô hình

Hệ thống sử dụng RBAC kết hợp quyền chức năng và phạm vi dữ liệu:

- `ADMIN`: toàn quyền; Backend cấp authority đặc biệt `*`. Quyền này không được lưu thành các dòng cấu hình và không thể bị thu hồi.
- `EMPLOYEE`: nhận danh sách quyền động từ bảng PostgreSQL `role_permissions`.
- `STUDENT`: chỉ truy cập nhóm `/student/**`; service luôn lấy sinh viên hiện tại từ access token và kiểm tra ownership trước khi đọc hoặc thay đổi bản ghi theo ID.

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
| `/student/**` | chỉ `STUDENT` và dữ liệu chính chủ |
| `/notifications/**`, `POST /attachments` | mọi tài khoản đã xác thực; service giới hạn theo người dùng hiện tại |

Khi Admin và Nhân viên có cùng nghiệp vụ và cùng phạm vi dữ liệu, hai role dùng chung một endpoint. Khi Sinh viên chỉ được thao tác dữ liệu chính chủ, API được tách sang `/student/**`. Không dùng segment `/me`; endpoint phiên đăng nhập là `GET /auth/session`.

## Audit log MongoDB

Mọi thay đổi cấu hình quyền, role tài khoản và trạng thái tài khoản được ghi bằng document `AuditLog` vào collection MongoDB `audit_logs`. Document lưu:

- `category`, `action`, `description`, `outcome`;
- ID, tài khoản, tên và role của người thao tác;
- `targetType`, `targetId`, `targetName`;
- dữ liệu trước và sau thay đổi ở dạng BSON có cấu trúc;
- request ID, HTTP method, endpoint, IP và user-agent;
- metadata mở rộng, phiên bản schema và thời gian UTC;
- index đơn và index ghép cho các hướng truy vấn audit phổ biến.

API `GET /management/audit-logs` trả tối đa 100 bản ghi mới nhất. Admin luôn truy cập được; Nhân viên chỉ truy cập khi được cấp quyền `nhat_ky_he_thong.xem`.

## Triển khai cơ sở dữ liệu

- MongoDB dùng biến `MONGODB_URI`; Spring tự tạo index vì `spring.data.mongodb.auto-index-creation=true`.
- Môi trường production dùng Hibernate `validate`, vì vậy phải chạy `src/main/resources/database/rbac_schema.sql` trên PostgreSQL trước khi phát hành phiên bản này.
