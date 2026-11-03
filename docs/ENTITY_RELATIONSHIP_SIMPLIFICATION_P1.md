# Tinh gọn quan hệ entity — P0/P1 (mốc lịch sử)

> P2–P4 đã được triển khai tiếp. Trạng thái mới nhất: [báo cáo hoàn tất](ENTITY_RELATIONSHIP_SIMPLIFICATION.md). Nội dung dưới đây ghi lại phạm vi commit `fa0a3da`.

Ngày triển khai: 03/11/2026. Nhánh: `refactor/simplify-entity-relations`, tách từ `main` tại `1f02665`.

Thực hiện phạm vi P0/P1 của `../../docs/plans/ENTITY_RELATIONSHIP_SIMPLIFICATION_PLAN.md` ở thư mục workspace cha. P2–P4 được hoãn theo plan mới: chưa thay đổi snapshot vị trí, các association đăng ký/nhận/chuyển/trả phòng hoặc schema production.

## Thay đổi thực tế

| Entity | Association bỏ | Đọc qua | Cột ghi tương thích |
|---|---|---|---|
| `Room` | `building` | `floor.building`, getter derived `getBuilding()` | `legacyBuildingId` → `rooms.building_id` |
| `RoomUtilityReport` | `room` | `bill.room`, `getRoom()`/`roomId()` derived | `legacyRoomId` → `room_id` |
| `RoomUtilityViolation` | `room` | `bill.room`, `getRoom()`/`roomId()` derived | `legacyRoomId` → `room_id` |
| `RoomUtilityDisciplineProposal` | `room` | `bill.room`, `getRoom()`/`roomId()` derived | `legacyRoomId` → `room_id` |

Các cột, NOT NULL và FK cũ được giữ nguyên. Field legacy không có setter/getter công khai; được đồng bộ khi gán quan hệ nguồn và trước persist/update. Không có getter derived nào tự gọi repository.

- `RoomService` vẫn xác thực `buildingId` của request khớp tòa của tầng; API request/response không đổi.
- `FloorService` đồng bộ cột `rooms.building_id` khi chuyển tầng sang tòa khác để rollback không đọc vị trí lỗi thời.
- `RoomRepository`, `BedRepository`, truy vấn dashboard, filter phòng và các đường allowlist AI đi qua `floor.building`.
- Violation query dùng `bill.room.id`. Fetch plan nạp `bill` cho các danh sách report/violation/proposal và nạp `floor.building` cho danh sách phòng.
- `RoomDeletionPolicy` vẫn đếm đủ ba loại chứng từ qua `bill.room`; việc bỏ mapping không cho phép xóa phòng đã có dữ liệu.
- `RoomUtilityBill.room` không cập nhật sau khi đã gán; setter từ chối đổi sang phòng khác và join column `updatable=false`.
- Giữ nguyên `roomCode` lịch sử, vai trò sinh viên/người thao tác, cascade, khóa, webhook/idempotency và `@Version`.
- Giữ nguyên 53 entity; từ 135 còn **131 quan hệ độc lập** (129 association + 2 kế thừa), không phải 111. Còn 20 mục thuộc P2 chưa triển khai.

## Tính tương thích API

Không sửa controller, DTO request/response, security, rate-limit hoặc handler lỗi so với `main`. Các endpoint, HTTP method, tên trường JSON và biểu thức `@PreAuthorize` được giữ nguyên.

Kiểm thử HTTP dùng MockMvc + method-security interceptor thật + controller/service/repository thật trong một transaction kiểm thử. Các collaborator ngoài phạm vi (notifier/directory/current-user) của vi phạm được mock; không mock service/refactor repository. Bao phủ:

- POST tạo/cập nhật/chi tiết phòng; mã phòng, giường và các trường `buildingId`, `buildingName`, `floorId` giữ nguyên.
- Cả `/management/rooms/search` và `/searchRequest`, phân trang và lọc theo tòa (gồm tòa không có dữ liệu).
- Sai tầng/tòa → 400; không có phòng → 404; validation và JSON không hợp lệ vẫn qua handler lỗi hiện tại.
- Sinh viên không được đọc quản lý phòng; nhân viên có quyền xem chỉ đọc được, không được tạo phòng.
- POST `/management/room-utilities/violations`: lọc qua `bill.room`, giữ `roomId`, `roomCode` lịch sử, sinh viên, hóa đơn và số tiền; sinh viên bị chặn khỏi endpoint quản lý.

Đây là kiểm chứng các API trực tiếp bị ảnh hưởng, không phải tuyên bố đã chạy end-to-end mọi API, JWT, Redis hoặc MQTT. Không sửa Figma theo yêu cầu mới nhất.

## P0 chỉ đọc trên database đang cấu hình

Script độc lập `scripts/EntityRelationPreflight.java` đọc `.env` hoặc các biến `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, kết nối JDBC read-only, bắt đầu transaction read-only ở phía PostgreSQL, không khởi động Spring hoặc migration/seed. Chỉ in số đếm, không in connection string, bí mật hay nội dung bản ghi.

```powershell
java -cp '<postgresql-driver.jar>' scripts/EntityRelationPreflight.java
```

Báo cáo sinh ở `target/entity-refactor/preflight.json` (không đưa dữ liệu riêng vào git).

Kết quả ngày 03/11/2026:

- 30 phòng, 9 tầng; 0 lệch giữa `rooms.building_id` và `floors.building_id`.
- Cả ba nhóm report/violation/proposal đều 0 lệch so với phòng của hóa đơn.
- Bốn cột tương thích đều `varchar(36) NOT NULL`, khớp mapping mới; 0 sai lệch metadata.
- Hóa đơn điện nước và ba nhóm chứng từ hiện chưa có bản ghi. Kiểm tra dữ liệu rỗng không thay cho kiểm thử fixture.
- Database có 150 FK public tại thời điểm đọc. Không áp dụng migration bổ sung FK và không thay đổi dữ liệu.

Nếu script báo mismatch: dừng triển khai P1, giữ nguyên dữ liệu, xác định bản ghi cần xử lý; không tự backfill để ép kiểm tra qua.

## Kiểm chứng

`EntityRelationshipPhaseOneTest` dùng JPA độc lập, không `@SpringBootTest`, không nạp `.env`, seed, initializer hay dịch vụ bên ngoài. Mặc định dùng H2 in-memory. Có thể chạy trên PostgreSQL localhost với database cố định `entity_phase_one`; test từ chối URL remote/database khác vì dùng `create-drop`.

```powershell
.\mvnw.cmd -o '-Dtest=EntityRelationshipPhaseOneTest' test
.\mvnw.cmd -o '-Dtest=EntityRelationshipPhaseOneTest' '-Dentity.test.jdbc.url=jdbc:postgresql://127.0.0.1:55483/entity_phase_one' test
```

Bao phủ: đủ 53 entity, bốn association đã bỏ, khởi tạo toàn bộ JPA repository, allowlist AI, query phân trang và tổng hợp theo tòa/tầng, cột rollback trên insert/update, đồng bộ khi đổi tòa của tầng, lịch sử mã phòng, chính sách chặn xóa phòng và tính bất biến phòng của hóa đơn.

Kết quả chạy thực tế ngày 03/11/2026:

| Môi trường | Số test | Lỗi / bỏ qua | Kết quả |
|---|---:|---:|---|
| H2 2.4.240 in-memory | 10 | 0 / 0 | BUILD SUCCESS |
| PostgreSQL 18.3 localhost, fixture riêng | 10 | 0 / 0 | BUILD SUCCESS |

Kiểm tra bổ sung: `git diff --check` qua; các thư mục controller, DTO, security, exception, rate-limit không khác `main`. Toàn bộ repository JPA được khởi tạo trong kiểm thử; truy vấn dashboard tự tạo bằng EntityManager và các aggregate giường được thực thi với fixture. Không chạy lại suite cũ đã bị gỡ. Không có thay đổi Figma trong lượt triển khai này.

## Triển khai và rollback

1. Chạy lại preflight chỉ đọc trên database đích ngay trước triển khai; điều kiện là cả bốn mismatch bằng 0.
2. Không cần DDL cho P1. Giữ SQL seed tắt và dùng `JPA_DDL_AUTO=validate` trong đợt phát hành đã có schema; không đổi cấu hình môi trường thật trong nhánh này.
3. Triển khai backend từ nhánh sau khi kiểm tra/merge. Nhánh hiện chưa deploy, chưa push hoặc merge vào `main`.
4. Rollback bằng backend trước P1: các cột cũ tiếp tục được ghi nên không cần migration khôi phục dữ liệu. Không xóa cột/FK khi chưa hoàn thành giai đoạn dọn schema riêng.
5. P2/P3/P4 liên quan lịch sử, thanh toán, đổi giường chỉ tiếp tục khi có clone dữ liệu và kịch bản kiểm chứng theo plan; không coi P1 hoàn tất là toàn bộ mục tiêu 24 association đã triển khai.
