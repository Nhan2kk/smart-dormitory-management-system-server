# Quan hệ người xử lý yêu cầu

> Bản code hiện tại yêu cầu schema sạch và reset seed theo [POSTGRES_CLEAN_RESET.md](POSTGRES_CLEAN_RESET.md). Hướng dẫn rollback giữ cột legacy bên dưới là mốc trước reset; sau reset cần backup/schema tương thích.

Ngày: 03/11/2026. Nhánh: `refactor/simplify-entity-relations`. Bổ sung sau commit `be218ef` theo yêu cầu lưu người duyệt bằng quan hệ entity và giữ API hoạt động.

## Thay đổi

| Nguồn | Quan hệ mới | Khóa ngoại |
|---|---|---|
| `Registration` | `processedByUser: User` | `registrations.processed_by_user_id → users.id` |
| `RoomTransferRequest` | `processedByUser: User` | `room_transfer_requests.processed_by_user_id → users.id` |
| `RoomCheckoutRequest` | `processedByUser: User` | `room_checkout_requests.processed_by_user_id → users.id` |
| `SupportMaintenanceRequest` | `processedByUser: User` | `support_maintenance_requests.processed_by_user_id → users.id` |

Mỗi yêu cầu có **0..1 người xử lý chính gần nhất**; một tài khoản có thể xử lý **0..n yêu cầu**. Dùng `User` để hỗ trợ cả `Employee extends User` và admin không có hồ sơ Employee. Quyền thao tác vẫn kiểm tra tại controller/service theo RBAC; FK lưu danh tính của người đã thực hiện thao tác.

Các quan hệ đều `ManyToOne LAZY`, nullable, không cascade và không thêm collection ngược trên User/Employee. Chúng bị loại khỏi `toString`/`equals` để tránh tải dữ liệu hoặc đệ quy. Các thao tác ghi dùng `recordProcessing(User)` để cập nhật đồng thời khóa ngoại và username snapshot; không còn setter công khai sửa riêng hai giá trị này. Model chỉ nhận actor EMPLOYEE/ADMIN có ID và username; service lấy actor từ tài khoản đăng nhập, không lấy từ payload client.

Chuỗi `processedBy` vẫn lưu username tại thời điểm xử lý và vẫn là field API cũ. Đổi username hoặc khóa/xóa mềm nhân viên không làm thay đổi lịch sử này; liên kết tài khoản tiếp tục dùng ID. FK chặn xóa cứng tài khoản còn được tham chiếu. Xóa yêu cầu không xóa tài khoản.

Đăng ký được SePay tự duyệt giữ `processedBy="sepay"`, `processedByUser=null`. Tự hoàn tất chuyển/trả phòng tiếp tục giữ người xử lý đã ghi trước đó. Xác nhận sửa chữa của sinh viên hoặc của hệ thống vẫn là `completedBy`, không ghi đè nhân viên xử lý chính.

## Rà soát toàn bộ quan hệ

- Giữ đủ **53 entity** và toàn bộ **109 association** sau đợt tinh gọn trước; chỉ thêm 4 vai trò người xử lý cần thiết. Hiện có **113 association sở hữu + 2 kế thừa = 115 quan hệ**. Có 10 field chiều ngược `mappedBy`, đã kiểm tra từng field trỏ đúng association sở hữu.
- Danh mục reflection của code biên dịch phải khớp chính xác `src/test/resources/entity-relation-target-associations.json`; không chỉ so tổng số quan hệ. 24 association dư đã bỏ vẫn không xuất hiện lại.
- Sinh viên tạo đơn khác người xử lý; người đang ở giường khác chủ biên bản; phòng hiện tại khác snapshot tòa/tầng lịch sử; biên bản trước và sau chuyển phòng giữ vai trò riêng. Không cắt những quan hệ này để ép đồ thị thành cây.
- Đã rà các chuỗi `*By`: người kiểm tra, xác nhận hoàn tiền, hoàn tất bắt buộc, người tạo và thông tin chứng từ tiếp tục là snapshot của từng thao tác. Đợt này thêm bốn liên kết người xử lý chính, không nối mỗi chuỗi audit thành một association mới. `documentIssuedBy` là cơ quan cấp giấy tờ của sinh viên, không phải tài khoản nhân viên.
- Toàn bộ JPA repository/JPQL/derived query, AI allowlist và các luồng lưu trú được chạy lại. Không thêm EAGER, OSIV hoặc fetch người xử lý vào các DTO vốn chỉ dùng username snapshot.

## Kiểm chứng API

**24 test H2, 26 test PostgreSQL 18.3 (24 test chính + 1 clone chỉ đọc + 1 test khởi động migration), không lỗi.**

- Request/response/controller không đổi. Baseline **7 response record** so với `main` được kiểm tra, có thêm response bảo trì vào danh mục kiểm chứng.
- HTTP qua controller/service/repository thật: nhân viên xử lý cả bốn loại yêu cầu, admin xử lý được dù không có Employee; JSON vẫn trả `processedBy`, không trả entity User hoặc dữ liệu tài khoản. Nhân viên chỉ có quyền xem và sinh viên bị chặn xử lý; yêu cầu không tồn tại vẫn 404.
- Luồng duyệt đăng ký → nhận phòng → duyệt chuyển phòng → duyệt trả phòng chạy bằng service/repository thật; xác nhận FK người duyệt ở từng bước. SePay tự duyệt không gán nhầm người; số tiền giữ nguyên.
- Kiểm tra rename/xóa mềm tài khoản, lazy loading, snapshot username, dữ liệu cũ chưa nối, truy vấn yêu cầu qua người xử lý và không cascade xóa tài khoản.
- Clone PostgreSQL được chạy migration **hai lần**, sau đó audit FK/column và Hibernate `validate` cùng SELECT trên toàn bộ model. FK của clone tăng từ 150 lên 154, dữ liệu cũ được giữ.

Mock chỉ áp dụng cho dịch vụ ngoài luồng và side effect; không xác nhận E2E ngân hàng, gửi thông báo hoặc toàn bộ web/mobile.

## Migration trước khi triển khai

Schema phải được áp dụng **trước Hibernate validate**. Profile `prod` bật `SCHEMA_MIGRATIONS_ENABLED=true` mặc định; ứng dụng sẽ tự chạy [2026_11_03_request_processors.sql](../src/main/resources/database/migrations/2026_11_03_request_processors.sql) khi tài khoản DB có quyền ALTER/CREATE. Có thể áp dụng thủ công trước deploy bằng tài khoản quản trị; script chạy lặp lại được. Migration này đã thử trên localhost clone; chưa áp dụng lên database nguồn.

```powershell
psql -v ON_ERROR_STOP=1 -f src/main/resources/database/migrations/2026_11_03_request_processors.sql
psql -v ON_ERROR_STOP=1 -f scripts/entity-relation-release-check.sql
```

Dùng cấu hình kết nối của môi trường triển khai; không ghi password vào command/history. Release guard đã bao gồm `request-processor-audit.sql`. Giữ `JPA_DDL_AUTO=validate`, `SQL_INIT_MODE=never` sau khi chuẩn bị schema.

Migration thêm 4 cột nullable, 4 FK tới User và 4 index. Chạy lặp lại không nhân đôi cấu trúc, không xóa hoặc sửa username lịch sử. Những bản ghi cũ chỉ có username giữ liên kết null: username hiện tại trùng không đủ chứng minh danh tính trong quá khứ nếu tài khoản đã đổi tên/tái sử dụng. Chỉ backfill khi có bằng chứng xác nhận từng danh tính.

Rollback ứng dụng về `be218ef` hoặc artifact trước đó và giữ 4 cột nullable; bản cũ bỏ qua chúng, vẫn đọc `processedBy`. Không cần xóa FK/cột hoặc phục hồi dữ liệu để rollback code. Không deploy hoặc merge main trong tác vụ này.

## Xác minh khởi động trước deploy

Lượt kiểm tra deploy phát hiện `ResourceDatabasePopulator` tách sai dấu chấm phẩy trong khối PostgreSQL `DO $migration$...`. Đã sửa `SchemaMigrations` để script có chỉ thị `-- @statement-separator: EOF` được gửi nguyên khối tới JDBC. Các migration SQL thường vẫn dùng cách tách cũ.

`RequestProcessorMigrationTest` dùng đúng `SchemaMigrationConfig` của production trong Spring context: khám phá hai script, áp dụng trước EntityManagerFactory, chạy Hibernate `validate`, rồi chạy lại migration. Đã qua trên một clone mới chưa có cột người xử lý, giữ nguyên số đơn và xác nhận đủ 4 FK hợp lệ.

Cấu hình khi deploy: `SCHEMA_MIGRATIONS_ENABLED=true`, `JPA_DDL_AUTO=validate`, `SQL_INIT_MODE=never`. Nếu tắt migration tự động, cần chạy script thủ công trước. Không xác nhận môi trường production hoặc health bên ngoài vì chưa deploy; `.env.production` không có trong workspace này.
