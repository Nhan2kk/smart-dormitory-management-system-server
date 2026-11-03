# Reset PostgreSQL sạch và nạp seed mặc định

Phạm vi đã chọn: PostgreSQL, bộ `seed.sql` → `seed_facilities.sql` → `seed_relationship_defaults.sql`. MongoDB, Redis, file Cloudinary và các schema ngoài `public` không bị reset.

Bản code này đã bỏ **12 cột legacy** từng giữ để rollback, cùng callback/query đồng bộ của chúng. Các tòa/tầng snapshot lịch sử vẫn giữ ID và được bảo vệ bằng 12 FK riêng. Mô hình vẫn có 53 entity, 113 association sở hữu và 2 kế thừa. API giữ nguyên DTO và quyền.

**Không deploy bản này lên schema cũ chưa reset.** Guard khởi động chỉ đọc metadata và báo lỗi nếu còn cột legacy; nó không tự DROP hoặc reset dữ liệu. Lựa chọn reset sẽ thay dữ liệu hiện tại bằng bộ seed, không bảo toàn các đơn/chứng từ hiện tại trong database đang chạy. Bản backup lưu riêng để phục hồi.

## Quy trình đã chuẩn bị

1. Dừng backend và các worker ghi PostgreSQL.
2. Chạy dry-run để xác định đúng host, port, database và kiểm tra bảng ngoài phạm vi.
3. Chỉ khi có `-Apply -ApplicationStopped -ConfirmTarget` khớp chính xác, script mới tạo backup `pg_dump` vào `target/reset/backups` rồi thực hiện reset.
4. Reset 68 bảng ứng dụng theo metadata JPA trong **một transaction**, không DROP DATABASE/schema, không dùng CASCADE. Bảng public không thuộc model, RLS hoặc trigger tùy chỉnh sẽ khiến preflight từ chối để tránh mất cấu hình bảo mật. Phụ thuộc từ schema khác sẽ chặn DROP và toàn bộ transaction rollback.
5. Tạo schema từ model hiện tại; áp migration nhân viên, người xử lý, snapshot FK; nạp ba seed; kiểm tra số lượng rồi commit. Seed lỗi hoặc không đúng số lượng thì rollback.
6. Chạy audit/Hibernate validate; khởi động backend với `JPA_DDL_AUTO=validate`, `SQL_INIT_MODE=never`, `SCHEMA_MIGRATIONS_ENABLED=true` và kiểm tra API.

Các cột bỏ hẳn: `rooms.building_id`; `room_id` trên report/violation/discipline điện nước; `registrations.room_id`; `check_in_records.student_id/room_id`; `room_checkout_requests.room_id`; `room_transfer_requests.current_room_id/desired_room_id`; `residency_records.room_id/old_room_id`.

## Lệnh chạy trên Windows

Cần JDK 21+, Maven wrapper và PostgreSQL client (`PostgresBin` mặc định PostgreSQL 18). Script không tự chạy khi ứng dụng khởi động.

```powershell
# Chỉ kiểm tra database cấu hình trong .env/environment. Không đổi dữ liệu.
& ./scripts/Reset-PostgresWithSeeds.ps1 -UseConfiguredDatabase

# Chỉ tạo backup cục bộ (xuất dữ liệu cần được chủ dữ liệu cho phép), không reset.
& ./scripts/Reset-PostgresWithSeeds.ps1 -UseConfiguredDatabase -BackupOnly

# Chạy sau khi đã dừng backend, kiểm tra target và chấp nhận xóa dữ liệu hiện tại.
# Thay HOST:PORT/DATABASE bằng đúng target mà dry-run in ra.
& ./scripts/Reset-PostgresWithSeeds.ps1 -UseConfiguredDatabase -Apply -ApplicationStopped -ConfirmTarget 'HOST:PORT/DATABASE#account-FINGERPRINT'
```

Để chỉ thử localhost, truyền `-JdbcUrl 'jdbc:postgresql://127.0.0.1:55483/DB_TEST' -DbUser entity_test`. Target remote có fingerprint tài khoản để phân biệt các project dùng chung Supabase pooler. Password lấy từ `RESET_DB_PASSWORD`; không đưa password vào command/history. `-Offline` dùng Maven cache có sẵn. Script khôi phục environment sau khi chạy.

Backup chứa dữ liệu ứng dụng hiện tại, nằm trong `target` và không commit. Giữ backup ở nơi bền vững trước khi dọn workspace/build. Khi cần phục hồi, restore backup vào database mới, kiểm chứng rồi đổi `DB_URL` cùng artifact code tương thích; không trộn backup schema cũ vào bản đang yêu cầu schema sạch.

## Kết quả seed mong đợi

- 210 sinh viên, 420 liên hệ khẩn cấp, 30 phòng, 30 thiết bị IoT, 2 hồ sơ nhân viên.
- Đơn đăng ký/lưu trú/chuyển/trả phòng bắt đầu trống; cơ sở vật chất được nạp theo seed. Seed gốc có 7 giường gán sinh viên mẫu nhưng không có lịch sử đăng ký/lưu trú tương ứng; các luồng cần lịch sử phải tạo qua API trước hoặc bổ sung seed nghiệp vụ riêng. Quy trình này không tự tạo giao dịch tài chính giả.
- Tài khoản mẫu: `admin`, `employee01`, sinh viên đăng nhập bằng MSSV; password seed chung `123456789`. Các kiểm thử đã xác minh BCrypt của cả ba nhóm.
- 12 cột legacy không tồn tại; 12 FK snapshot và 4 FK người xử lý hợp lệ. Reset phải kiểm tra đủ 30 thiết bị IoT và liên kết đúng phòng.

Không dùng `seed_current.sql` trong quy trình này. Seed mặc định đã được sửa để không tạo lại `rooms.building_id`.

## Kiểm chứng

Đã reset thành công hai lần trên database PostgreSQL localhost riêng; mỗi lần đều có backup, số lượng seed giữ đúng và không nhân đôi. Đã chạy 24 test H2, 28 test PostgreSQL gồm API/service/repository, startup migration, Hibernate validate và seed/account/schema. Đã thử chặn RLS trên localhost và xác nhận dữ liệu không đổi. Các thử nghiệm không reset database nguồn. Bước backup Supabase ra máy ban đầu bị auto-review từ chối do chưa có sự đồng ý rõ ràng; người dùng sau đó đã cho phép backup cục bộ. Backup nguồn đã tạo và kiểm tra archive thành công (68 bảng public). Reset nguồn vẫn cần xác nhận backend đã dừng và chấp nhận thay dữ liệu bằng seed. Việc reset database đang dùng cần xác nhận target và dừng backend trước.

## Kết quả áp dụng nguồn

Ngày 03/11/2026, người dùng yêu cầu thực hiện reset và sẽ chạy BE sau đó. Đã tạo backup mới, reset commit trên Supabase PostgreSQL 17.6 và kiểm chứng chỉ đọc: 53 entity Hibernate validate qua, 68 bảng ứng dụng/142 FK, 210 sinh viên/420 liên hệ/30 phòng/2 nhân viên/0 đăng ký. Audit không còn 12 cột legacy; đủ FK snapshot/người xử lý. Password seed admin/employee được xác minh. Workspace .env đặt JPA_DDL_AUTO=validate, SQL_INIT_MODE=never, SCHEMA_MIGRATIONS_ENABLED=true. Không khởi động BE thay người dùng. Backup/biên nhận chứa thông tin vận hành nằm trong target/reset, không commit.

## Bổ sung thiết bị IoT sau reset

Bộ seed SQL ban đầu bỏ sót 30 thiết bị vốn do IotDeviceService tạo khi BE khởi động. Đã khôi phục đúng 30 bản ghi từ backup trước reset vào Supabase, giữ ID/cấu hình/lịch sử ping và remap room_id theo room_code của 30 phòng mới. Không reset lại database.

Đã bổ sung cùng 30 mã ESP32_IOT_01..30 vào seed_facilities.sql, nối room_id ngay lúc seed; reset phải kiểm tra đủ 30 thiết bị. Khởi động BE chỉ bổ sung mã còn thiếu, không ghi đè tên, trạng thái, firmware, IP/MAC, cờ phần cứng và lastPingAt của thiết bị hiện có. Liên kết phòng thiếu có thể được bổ sung theo room_code.
