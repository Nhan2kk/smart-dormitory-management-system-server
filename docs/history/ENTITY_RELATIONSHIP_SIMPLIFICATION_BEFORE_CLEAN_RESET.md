# Tinh gọn quan hệ entity — hoàn tất P0–P4 trong code

Ngày: 03/11/2026. Nhánh: `refactor/simplify-entity-relations`, từ `main` tại `1f02665`.

Đã bỏ đủ **24 association dư** trong plan và bổ sung **4 quan hệ người xử lý cần thiết** theo yêu cầu tiếp theo. Giữ **53 entity**, hiện có **113 association sở hữu + 2 kế thừa = 115 quan hệ** (mốc trước khi bổ sung người xử lý là 111). Danh mục lấy từ reflection của model đã biên dịch, đối chiếu khớp toàn bộ quan hệ đích của plan. Commit `fa0a3da` chứa P0/P1; thay đổi tiếp theo hoàn thành P2–P4. Figma không nằm trong đợt sửa code này.

| Giai đoạn | Kết quả |
|---|---|
| P0 | Preflight chỉ đọc: phòng/tầng/tòa, điện nước, 7 cặp phòng–giường, chủ sở hữu nhận phòng, snapshot, IoT và metadata 24 cột. Clone PostgreSQL từ schema/dữ liệu hiện có. |
| P1 | Bỏ `Room.building` và 3 `room` trên chứng từ điện nước; đọc qua tầng hoặc hóa đơn. |
| P2 | Bỏ 20 association còn lại; map snapshot tòa/tầng vào cột có sẵn, phòng qua giường, sinh viên biên bản qua đơn đăng ký. |
| P3 | Cập nhật repository, JPQL, Criteria, AI allowlist, DTO, báo cáo thanh toán; fetch graph và nạp tên tòa/tầng theo lô. |
| P4 | Có SQL kiểm tra phát hành chạy lặp lại, profile `validate`/`never`, bản sao dữ liệu, migration bổ sung 4 FK người xử lý và hướng dẫn rollback. Chưa phát hành hoặc thay đổi database nguồn. |

## Mapping và dữ liệu lịch sử

| Entity | Association đã bỏ | Nguồn đọc |
|---|---|---|
| `Room` | `building` | `floor.building` |
| `RoomUtilityReport`, `RoomUtilityViolation`, `RoomUtilityDisciplineProposal` | `room` | `bill.room` |
| `Registration`, `RoomCheckoutRequest` | `building`, `floor`, `room` | `LocationSnapshot` và `bed.room` |
| `CheckInRecord` | `student`, `room` | `registration.student`, `bed.room` |
| `RoomTransferRequest` | 6 field tòa/tầng/phòng hiện tại và mong muốn | Hai snapshot và `currentBed.room`/`desiredBed.room` |
| `ResidencyRecord` | 6 field tòa/tầng/phòng mới và cũ | Hai snapshot và `bed.room`/`oldBed.room` |

`LocationSnapshot` là embeddable gồm `buildingId`, `floorId`, không thêm entity hoặc bảng. `@AttributeOverrides` giữ nguyên tên cột, độ dài 36 và nullability. Các cột phòng/sinh viên cũ vẫn ghi bằng scalar private trong callback persist/update, để bản cũ đọc được khi rollback. Không dùng các cột legacy làm nguồn suy luận nghiệp vụ.

`SnapshotLocationResolver` đọc đối tượng tòa/tầng theo ID lịch sử bên trong transaction; entity không tự gọi repository. Tên được đọc từ tòa/tầng đã tham chiếu như hành vi trước refactor, không giả lập một tên đã đóng băng trong quá khứ. Chuyển phòng sang tầng/tòa khác không làm thay đổi ID snapshot của đơn và lịch sử.

`Bed.room` và `RoomUtilityBill.room` không được chuyển sang phòng khác sau khi gán; setter chặn thay đổi và join column có `updatable=false`. Biên bản nhận phòng không lấy người sở hữu từ người đang ở giường. Factory kiểm tra đơn gốc thuộc đúng sinh viên chuyển phòng.

Các quan hệ có vai trò riêng vẫn giữ: chủ đơn, giường/người ở, hóa đơn/thanh toán, tài sản/biên bản, người đại diện/người trả tiền, tòa quản lý, đợt/quota và biên bản trước/sau chuyển phòng. Không ép toàn bộ đồ thị thành cây hoặc xóa FK để làm giảm số đường vẽ.

## API và truy vấn

- Giữ nguyên endpoint, request, component của 7 response record liên quan và annotation quyền trên controller. Baseline field lấy từ `main` nằm ở `src/test/resources/entity-relation-api-contract.json`.
- Filter phòng qua giường; filter tòa lịch sử và thống kê suất đăng ký theo embedded `buildingId`, không theo tòa hiện tại của phòng.
- AI giữ tên trường đầu ra cũ. `historicalBuildingName` là SQL formula chỉ đọc theo `registrations.building_id`; các truy vấn sở hữu biên bản dùng `registration.student.id`.
- Không đổi công thức tiền, thứ tự xử lý nghiệp vụ, cơ chế khóa, webhook hay sự kiện sau commit. Không bật OSIV hoặc EAGER toàn cục. Fetch graph chỉ nạp các quan hệ to-one cần cho chi tiết/trang; snapshot tên nạp tối đa hai truy vấn theo lô.

## Kiểm chứng đã chạy

- **H2: 24 test, 0 lỗi.** PostgreSQL **18.3: 26 test, 0 lỗi**, gồm 24 test nghiệp vụ/persistence/HTTP, 1 test clone chỉ đọc và 1 test cấu hình khởi động migration trước Hibernate.
- Toàn bộ JPA repository khởi tạo và kiểm tra JPQL/derived query; 53 entity còn nguyên và đủ 24 association đã biến mất; 113 association khớp danh mục đích hiện tại; 10 mappedBy trỏ đúng association sở hữu.
- Luồng thật: duyệt đăng ký → nhận phòng → hoàn tất chuyển phòng → trả phòng; kiểm tra giường, hồ sơ sinh viên, biên bản gốc/sau chuyển, tính lặp lại và giá trị tiền được giữ nguyên.
- HTTP bằng controller/service/repository thật cho phòng, điện nước, đăng ký, nhận phòng, chuyển phòng, trả phòng và cư trú. Kiểm tra JSON, phân trang/filter, 400/403/404, quyền sở hữu khi giường đổi người và bảo vệ dữ liệu trong truy vấn AI.
- Chuyển phòng sang tầng/tòa khác rồi đọc/cập nhật lịch sử; kiểm tra cột legacy và snapshot. Snapshot nullable và lịch sử vị trí cũ được kiểm tra riêng. Nạp 20 snapshot dùng 2 câu SQL.
- Clone hiện có 30 phòng, 9 tầng, 3 đăng ký, 1 nhận phòng, 1 hồ sơ cư trú và 150 FK trước migration, 154 FK sau khi thêm 4 người xử lý. Không có dữ liệu chuyển/trả phòng hoặc điện nước trên clone, nên các luồng đó kiểm chứng bằng fixture giao dịch rollback trên database test riêng.
- Hibernate `validate` và SELECT trên cả 53 model chạy được với schema clone sau migration bổ sung người xử lý. SQL release guard chạy được trong transaction chỉ đọc.

Test dùng mock cho dịch vụ ngoài luồng/side effect như thông báo, attachment, dịch vụ điện nước khi kiểm tra luồng lưu trú; không xác nhận việc gửi thông báo, ngân hàng hoặc toàn bộ web/mobile E2E.

## Chạy lại

Tại thư mục server, JDK 21:

```powershell
.\mvnw.cmd '-Dtest=EntityRelationshipSimplificationTest' test
```

Để dùng PostgreSQL test riêng, tạo database **`entity_phase_one`** trên localhost cho user `entity_test`, rồi chạy:

```powershell
.\mvnw.cmd '-Dtest=EntityRelationshipSimplificationTest' '-Dentity.test.jdbc.url=jdbc:postgresql://127.0.0.1:55483/entity_phase_one' test
```

Test trên database này dùng create/drop, chỉ chấp nhận đúng tên database và localhost. Không trỏ test này vào clone hoặc database ứng dụng.

Trước khi chạy test clone, áp dụng migration người xử lý lên clone bằng `psql -v ON_ERROR_STOP=1 -f src/main/resources/database/migrations/2026_11_03_request_processors.sql`. Script `scripts/New-EntityRefactorClone.ps1` dùng PostgreSQL client 18, đọc credentials từ `.env` hoặc environment, dump chỉ đọc và khôi phục vào database mới ở localhost. Script cần cluster `target/entity-refactor/pgdata-local` đã được `initdb -U entity_test -A trust --encoding=UTF8 --no-locale`; cluster được bind `127.0.0.1`. Dump, log, dữ liệu clone và cấu hình kết nối cục bộ nằm trong `target`, không commit.

```powershell
& ./scripts/New-EntityRefactorClone.ps1
$clone = Get-Content target/entity-refactor/phase2-clone.json | ConvertFrom-Json
& 'C:/Program Files/PostgreSQL/18/bin/psql.exe' -h 127.0.0.1 -p $clone.port -U entity_test -d $clone.database -v ON_ERROR_STOP=1 -f src/main/resources/database/migrations/2026_11_03_request_processors.sql
.\mvnw.cmd '-Dtest=EntityRelationshipCloneTest' "-Dentity.clone.jdbc.url=$($clone.jdbcUrl)" test
```

Test clone buộc kết nối chỉ đọc, `ddl-auto=validate`, không chạy Spring Boot, seed hoặc migration. `scripts/EntityRelationPreflight.java` chạy JDBC trực tiếp, đọc `.env`, chỉ xuất số lượng tổng hợp; kết quả ở `target/entity-refactor/preflight.json`.

## Phát hành và rollback

1. Lưu backup bằng quy trình vận hành hiện có; bản dump test chỉ bao gồm schema `public`, không thay thế backup toàn hệ thống. Chạy lại P0 preflight JDBC trên môi trường chuẩn bị phát hành. Dừng nếu có sai lệch, không tự sửa lịch sử.
2. Chạy migration `src/main/resources/database/migrations/2026_11_03_request_processors.sql` bằng quy trình quản trị, hoặc giữ `SCHEMA_MIGRATIONS_ENABLED=true` để ứng dụng tự chạy trước Hibernate khi tài khoản DB có quyền DDL. Bản mới đã hỗ trợ khối DO PostgreSQL trong runner. Sau khi migration xong chạy `scripts/entity-relation-release-check.sql` với `psql -v ON_ERROR_STOP=1` trước khi nhận traffic chính thức. Kích hoạt profile `entity-relations` **sau** profile môi trường, hoặc đặt `JPA_DDL_AUTO=validate`, `SQL_INIT_MODE=never`. Không dùng `ddl-auto=update` để thay schema cho đợt này.
3. Deploy bản đã kiểm chứng rồi smoke theo các endpoint trên. Đợt bỏ 24 association chỉ map lại cột cũ; phần người xử lý cần 4 cột nullable, FK và index. Không DROP hoặc tự BACKFILL username cũ; các cột legacy vẫn ghi.
4. Rollback bằng artifact/commit trước refactor (`1f02665` nếu rollback cả P1/P2; `fa0a3da` nếu chỉ rollback P2). Giữ `validate`/`never`. Đối chiếu cột legacy bằng release guard rồi kiểm tra detail/list và chủ sở hữu; không cần SQL phục hồi dữ liệu.
5. Dọn cột/FK dư là đợt riêng, ngoài bản đầu của plan này. Không xóa cột snapshot tòa/tầng; không triển khai lại toàn bộ migration nối FK cũ chỉ để bổ sung các association đã bỏ.

Chi tiết quan hệ người xử lý, audit, kiểm chứng API và migration: [REQUEST_PROCESSOR_RELATIONSHIPS.md](REQUEST_PROCESSOR_RELATIONSHIPS.md).

Trạng thái bàn giao: code và bộ kiểm chứng hoàn tất trên nhánh riêng; chưa push, merge vào `main`, deploy hoặc ghi thay đổi lên PostgreSQL nguồn.
