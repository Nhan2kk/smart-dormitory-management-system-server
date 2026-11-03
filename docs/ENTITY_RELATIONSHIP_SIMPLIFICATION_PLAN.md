# Kế hoạch tinh gọn quan hệ entity theo hướng đối tượng

Ngày triển khai: 03/11/2026. **Bổ sung hiện tại: schema sạch + reset seed theo mục 12; đã reset và kiểm chứng database nguồn ngày 03/11/2026.** Trạng thái: **đã hoàn tất code P0–P4 trên nhánh `refactor/simplify-entity-relations`; chưa phát hành lên môi trường nguồn**.

Phạm vi: 53 entity JPA trong `smart-dormitory-management-system-server`. Không thay đổi MongoDB, Redis, MQTT, web/mobile hoặc Figma trong đợt triển khai này; API giữ nguyên contract.

Figma: [sơ đồ class](https://www.figma.com/design/CysSfD1s3A78zMHbGMRFjQ?node-id=208-2).

## 1. Hướng thiết kế đã chốt trong cuộc trao đổi

- Giữ mô hình hướng đối tượng: service/repository có thể truy vấn qua các association cần thiết.
- Giảm tham chiếu trực tiếp dư thừa nếu đã có đường đi qua entity trung gian và đường đi đó đúng về nghiệp vụ.
- Không chuyển hàng loạt association thành chuỗi ID để làm sơ đồ trông giống cây.
- Cho phép vòng quan hệ có lý do nghiệp vụ; không ép toàn bộ mô hình thành một cây, không nối thêm entity chỉ để mọi bảng trông liên thông.
- Phân biệt vòng trong đồ thị lớp, quan hệ hai chiều `mappedBy`, vòng tham chiếu giữa các bản ghi và lỗi đệ quy JSON/`toString`. Một cặp hai chiều không phải hai association nghiệp vụ độc lập.
- Tách dữ liệu vị trí tại thời điểm phát sinh khỏi vị trí hiện tại: lịch sử không được thay đổi khi phòng đổi tầng/tòa hoặc sinh viên đổi giường.

Yêu cầu mới này ưu tiên hơn hướng “thêm quan hệ trực tiếp để nối tất cả bảng” trong tài liệu cũ `smart-dormitory-management-system-server/docs/PLAN_ENTITY_RELATIONSHIP_MAPPING.md`. Tài liệu cũ được giữ làm lịch sử, không áp dụng lại toàn bộ các quyết định cũ cho đợt refactor này.

## 2. Baseline trước refactor (main `1f02665`)

- 53 entity, 795 thuộc tính khai báo và 151 phương thức khai báo trong danh mục đã đọc.
- 143 field khai báo association JPA; 10 field là chiều ngược của association đã có.
- Sau khi gộp hai chiều: **133 association nghiệp vụ + 2 quan hệ kế thừa = 135 quan hệ**. Các vai trò khác nhau giữa cùng hai lớp vẫn được đếm riêng.
- Figma hiện có 53 lớp và **52 đường nối chính**. Các đường này có trong code nhưng không phải toàn bộ 135 quan hệ. Không dùng số đường trên hình để khẳng định code hiện tại không có vòng.
- `User` dùng kế thừa JOINED; `Student` và `Employee` giữ shared primary key với `User`.
- `spring.jpa.open-in-view=false`; mặc định `JPA_DDL_AUTO=update`, `SQL_INIT_MODE=never`. Cần kiểm soát DDL khi triển khai refactor.
- Baseline chưa có `src/test`; nhánh triển khai đã bổ sung 19 kiểm thử cô lập và 1 kiểm tra clone PostgreSQL chỉ đọc. Xem trạng thái và bằng chứng ở mục 9.

## 3. Quy tắc chọn quan hệ giữ lại

Giữ association khi ít nhất một điều sau đúng:

1. Nó biểu diễn chủ thể hoặc đối tượng nghiệp vụ độc lập: sinh viên của đơn, giường được đặt, tài sản được kiểm tra, hóa đơn của lần thanh toán.
2. Nó là vai trò riêng: người trả tiền khác người đại diện phòng; người ghi nhận, người xử lý và người kết luận sự cố có thể khác nhau.
3. Nó biểu diễn hai thời điểm khác nhau: giường hiện tại/giường mong muốn, vị trí cũ/vị trí mới, biên bản gốc/biên bản sau chuyển phòng.
4. Thiếu đường đi thay thế tương đương cho mọi trường hợp hợp lệ, kể cả dữ liệu cũ và quan hệ nullable.
5. Nó phục vụ quyền truy cập, khóa cạnh tranh, đối soát hoặc truy vết tài chính mà đường đi thay thế có thể thay đổi kết quả.

Không coi việc tìm được một đường đi bất kỳ trong đồ thị là đủ để bỏ association. Ví dụ, không suy ra chủ đơn đăng ký từ `bed.student`: sinh viên đang ở giường có thể thay đổi sau khi đơn được lập.

## 4. Thiết kế đề xuất: 24 association có thể tinh gọn

Đây là đích refactor có điều kiện dữ liệu, không phải danh sách xóa FK ngay. Các mục lịch sử phải giữ nguyên giá trị cũ bằng snapshot trước khi gỡ mapping entity. Nếu kiểm chứng phát hiện hai giá trị có ý nghĩa độc lập thì giữ association và cập nhật lại thiết kế.

| Nhóm | Mapping trực tiếp dự kiến bỏ | Đường truy vấn đối tượng / cách giữ dữ liệu |
|---|---|---|
| `Room` | `building` (1) | Vị trí hiện tại qua `room.floor.building`. Request vẫn nhận `buildingId`; xác thực nó khớp `floor.building.id`. |
| `Registration` | `building`, `floor`, `room` (3) | Giữ `student`, `campaign`, `bed`. Vị trí hiện tại qua `bed.room.floor.building`; vị trí lúc lập đơn nằm trong `locationSnapshot`. |
| `CheckInRecord` | `student`, `room` (2) | Chủ thể qua `registration.student` (biên bản sau chuyển phòng dùng đơn gốc của chính sinh viên đó — `CheckInRecordFactory.findBaseRegistration`); xác thực khớp người chuyển phòng nếu có. Phòng qua `bed.room`; cột `room_id` cũ vẫn ghi bằng `legacyRoomId` cho tới P4. Không lấy lịch sử từ sinh viên hiện đang ở giường. |
| `RoomCheckoutRequest` | `building`, `floor`, `room` (3) | Giữ `student`, `bed`; thêm `locationSnapshot`, ánh xạ lại các cột vị trí cũ. |
| `RoomTransferRequest` | `currentBuilding`, `currentFloor`, `currentRoom`, `desiredBuilding`, `desiredFloor`, `desiredRoom` (6) | Giữ `student`, `currentBed`, `desiredBed`, `originCheckIn`. Dùng `currentLocationSnapshot` và `desiredLocationSnapshot` cho dữ liệu tại thời điểm yêu cầu/chốt chuyển. |
| `ResidencyRecord` | `building`, `floor`, `room`, `oldBuilding`, `oldFloor`, `oldRoom` (6) | Giữ `student`, `bed`, `oldBed` và các nguồn đăng ký/chuyển/trả phòng. Dùng `locationSnapshot`, `oldLocationSnapshot`; không tính lại lịch sử từ cấu trúc cơ sở vật chất hiện tại. |
| `RoomUtilityReport` | `room` (1) | Qua `report.bill.room`, sau khi xác minh toàn bộ dữ liệu cũ khớp nhau. |
| `RoomUtilityViolation` | `room` (1) | Qua `violation.bill.room`, giữ nguyên sinh viên bị ghi lỗi và báo cáo nguồn. |
| `RoomUtilityDisciplineProposal` | `room` (1) | Qua `proposal.bill.room`, giữ nguyên sinh viên và người xử lý. |

Nếu cả 24 mục đạt điều kiện, đích là **109 association JPA + 2 kế thừa = 111 quan hệ**, giảm khoảng **18%** so với 135. Đây là giảm có căn cứ nghiệp vụ, không đặt một con số nhỏ hơn bằng cách bỏ quan hệ cần dùng. Các collection `mappedBy` còn hữu ích được giữ; không tự động bỏ cascade/orphanRemoval chỉ để giảm số đường.

### 4.1. `LocationSnapshot` là value object, không phải entity mới

- **Phòng luôn suy ra qua giường, không cần chụp lại.** `Bed.room` không bao giờ đổi: `RoomService.resizeBeds` chỉ tạo/xóa giường, không chuyển giường sang phòng khác. Vì vậy `room` của đơn, biên bản, yêu cầu và hồ sơ lưu trú luôn bằng `bed.room` (hoặc `oldBed.room`, `currentBed.room`, `desiredBed.room`) — kể cả trong quá khứ.
- **Chỉ tòa và tầng có thể đổi theo thời gian.** `RoomService.updateRoom` cho phép chuyển phòng sang tầng khác (và tòa của tầng đó). Do đó `@Embeddable LocationSnapshot` chỉ gồm `buildingId` và `floorId` tại thời điểm phát sinh; có thể bổ sung tên/mã chụp lại nếu cần hiển thị lịch sử chính xác.
- `CheckInRecord` không cần snapshot: phòng lấy qua `bed.room`, sinh viên lấy qua `registration.student`.
- Dùng `@AttributeOverrides` để map snapshot vào các cột `building_id`, `floor_id`, `old_*`, `current_*`, `desired_*` đang có; giữ chính xác kiểu, độ dài, nullability và giá trị.
- **Cột `room_id` cũ:** nhiều cột đang `NOT NULL` (ví dụ `check_in_records.room_id`). Ở bản đầu vẫn ghi cột này bằng một thuộc tính scalar `legacyRoomId` (gán từ `bed.room.id` khi tạo bản ghi, không đọc lại để suy luận nghiệp vụ). Chỉ bỏ ghi cột sau migration P4 nới `NOT NULL` hoặc xóa cột.
- Không thêm bảng thứ 54. `@Embedded` không tạo association đến entity cơ sở vật chất.
- ID snapshot là dữ liệu lịch sử, không thay thế các association nghiệp vụ như `student`, `bed`, `bill`, `asset`.
- Bản ghi mới chụp snapshot trong cùng transaction lúc tạo/chốt nghiệp vụ. Bản ghi cũ lấy ID từ cột cũ; không backfill tên lịch sử bằng tên hiện tại rồi coi đó là tên chính xác trong quá khứ.
- Có thể giữ getter đọc tương thích được ghi rõ là derived, ví dụ `Room.getBuilding()` qua `floor.building`, `Registration.getRoom()` qua `bed.room` hoặc `CheckInRecord.getStudent()` qua `registration.student`. Dùng property không persistent/`@Transient` nếu cần, không giữ thêm entity field hay setter ghi một association thứ hai. Getter entity không được gọi repository để nạp lại dữ liệu snapshot.

### 4.1b. Các trùng lặp đã xem xét và quyết định giữ

| Chỗ | Quyết định | Lý do |
|---|---|---|
| `SupportMaintenanceRequest.building`, `.room` | Giữ | Sự cố ở khu vực chung có `room = null` nhưng vẫn cần tòa; không suy ra được từ sinh viên vì người báo có thể đã chuyển phòng. |
| `RoomUtilityBill.roomCode` cạnh `room` | Giữ, ghi rõ là snapshot | Mã phòng in trên hóa đơn tại thời điểm phát hành. |
| `RoomUtilityViolation.roomCode`, `RoomUtilityDisciplineProposal.roomCode` | Giữ, ghi rõ là snapshot | Hiển thị lịch sử; association `room` bị bỏ ở mục 4 nhưng chuỗi hiển thị giữ nguyên. |
| `IotDevice.roomCode`, `IotIncident.roomCode` cạnh `room` | Giữ | `roomCode` là khóa trao đổi với IoT Service (MQTT/REST); association `room` dùng cho truy vấn phía server. P0 phải kiểm tra hai giá trị khớp nhau. |
| `RefundLog.roomCode`, `targetRoomCode` | Giữ (chuỗi) | Chứng từ tài chính, không đổi theo dữ liệu cơ sở vật chất. |

### 4.2. Những quan hệ không cắt chỉ vì có vòng

- `Registration.student` và `Bed.student`: một bên là chủ đơn, một bên là người đang ở; không tương đương.
- `Employee.buildings`: phân công nhiều tòa, không đổi thành “mỗi tòa chỉ một nhân viên”.
- `Asset.building/floor/room`: `AssetService` cho phép vị trí nullable và tài sản ở khu vực chung. Không mặc định mọi tài sản đều có phòng để bỏ hai cấp còn lại.
- `RegistrationCampaign.selectedBuildings` và `RegistrationCampaignBuildingQuota`: phạm vi được chọn và chỉ tiêu là hai dữ liệu riêng; chưa bỏ collection chọn tòa khi chưa chứng minh quota phủ đủ mọi phạm vi hợp lệ.
- `RoomTransferRequest.originCheckIn` và `CheckInRecord.roomTransferRequest`: biên bản nguồn và biên bản sau chuyển là hai vai trò/thời điểm khác nhau.
- Các liên kết lần thử thanh toán, giao dịch SePay và hóa đơn: cần xử lý retry, giao dịch thủ công/không có attempt, webhook đến muộn và đối soát. Không xóa một cạnh trong tam giác tài chính nếu chưa có thiết kế thay thế và backfill được chứng minh.
- `representative`, `payer`, `reporter`, `accusedStudent`, `previousRepresentative` và các actor duyệt/thu tiền/kết luận: giữ vai trò riêng; không gom thành một người dùng duy nhất.
- Các association User/RBAC, khóa chính dùng chung, sở hữu asset evaluation, thứ tự `@OrderBy`, cascade và orphanRemoval: giữ hành vi hiện có trừ khi có thay đổi riêng được kiểm chứng.

Vì vậy thiết kế này vẫn có vòng hợp lệ. Giảm đường nối dư không đồng nghĩa xóa mọi vòng trong code hoặc trong đồ thị FK PostgreSQL.

## 5. Cách thể hiện trên Figma

- Gắn nhãn **THIẾT KẾ ĐỀ XUẤT — chưa triển khai code**.
- Giữ đủ 53 entity PostgreSQL trong **khung màu nâu** (`PostgreSQL · Unified class diagram`); mọi lớp và đường nối nằm gọn trong khung, xếp 8 cột trải đều theo chiều dọc. Hình này không chứa MongoDB hoặc enum; nếu báo cáo cần thì làm hình riêng.
- Cập nhật thuộc tính của 9 entity ở mục 4: bỏ mapping dư, thể hiện `LocationSnapshot` (tòa/tầng) và đường truy vấn thay thế (phòng qua giường).
- **Đường nối trên hình là cây khung 52 quan hệ** (mỗi lớp nối tới lớp cha nghiệp vụ chính, kể cả 2 quan hệ kế thừa) và **không có giao cắt**. Cây khung chọn từ quan hệ thật trong thiết kế đích; các association còn lại (vai trò người thao tác, vai trò thứ hai giữa cùng cặp lớp, liên kết tài chính phụ) ghi thành thuộc tính có kiểu trong lớp và trong danh mục phụ lục của plan.
- Không tuyên bố code chỉ có 52 quan hệ hoặc không có vòng. Ghi chú trên hình: “Hình vẽ cây khung 52 quan hệ chính; thiết kế đích có 109 association + 2 kế thừa.”
- Khi tạo bản triển khai đầy đủ sau refactor: đối chiếu toàn bộ mapping với manifest; hai chiều `mappedBy` chỉ vẽ một association. Có thể gộp đường cùng cặp lớp bằng nhãn nhiều vai trò, nhưng vẫn ghi rõ từng role và bội số.

## 6. Thứ tự triển khai code sau khi xem xét plan

### Phạm vi theo giai đoạn

Theo yêu cầu triển khai toàn bộ plan, P0–P4 đã được thực hiện trong code trên nhánh riêng. Điều kiện mở P2 đã đáp ứng: có clone dữ liệu PostgreSQL, kiểm tra chỉ đọc, test persistence/HTTP và smoke luồng lưu trú. P4 chuẩn bị đầy đủ release guard, profile validate/never và rollback; phát hành production là bước vận hành chưa thực hiện.

### Liên hệ với migration nối FK đang chờ

Migration bổ sung FK lên Supabase (đợt nối quan hệ trước) **chưa áp dụng**. Trước khi chạy, rà lại: plan này giữ nguyên cột và FK vật lý ở bản đầu nên các FK cho `building_id`/`floor_id`/`room_id` vẫn hợp lệ; nhưng không thêm FK mới nào chỉ phục vụ association sẽ bị bỏ ở mục 4. Ghi rõ trong migration cột nào là snapshot để lần dọn dẹp P4 không xóa nhầm.

### P0 — Chốt danh mục và kiểm tra dữ liệu

1. Chụp danh mục entity/association hiện tại từ source, bản schema, các index/FK và số lượng bản ghi. Không suy ra số FK thật từ số field Java.
2. Đối chiếu `rooms.building_id` với `floors.building_id` qua `rooms.floor_id`.
3. Đối chiếu `check_in_records.student_id` với `registrations.student_id`; kiểm tra cả `check_in_type=ROOM_TRANSFER`, dữ liệu cũ và nguồn nullable.
4. Đối chiếu các `room_id` ở report/violation/proposal với `room_utility_bills.room_id`; ghi riêng bản ghi lệch, không tự sửa hàng loạt.
5. Đối chiếu các bộ vị trí ở đơn/lưu trú/chuyển/trả phòng với bed/room hiện tại. Chênh lệch lịch sử không mặc định là dữ liệu sai; bảo tồn trong snapshot.
6. Chụp API/DTO mẫu và kết quả các truy vấn đang dùng. Nếu một điều kiện không đạt, giữ mapping tương ứng, ghi lý do và cập nhật Figma trước khi triển khai.

### P1 — Nhánh nhỏ: cơ sở vật chất và dữ liệu điện nước suy ra được

1. Sửa `Room`: đọc tòa qua `floor.building`; cập nhật `RoomService`, `RoomRepository`, import, thống kê, filter và factory response.
2. Bỏ ba room association trùng trên report/violation/proposal sau khi P0 xác nhận đúng; dùng `bill.room` và ngăn đổi phòng của hóa đơn đã phát hành.
3. API nhận/trả `buildingId`, `roomId` giữ nguyên; không bắt web/mobile đổi cấu trúc request vì thay đổi nội bộ entity.
4. Chạy compile và kiểm tra các truy vấn thực tế của nhánh này trước khi sang bước lịch sử.

### P2 — Snapshot vị trí và chủ thể nhận phòng

1. Thêm value object `LocationSnapshot` (tòa, tầng) và map các snapshot vào cột cũ; phòng luôn đọc qua giường; giữ `legacyRoomId` cho cột `room_id` còn `NOT NULL`. Thêm cột tên/mã nullable chỉ khi đã có migration/backfill rõ ràng.
2. Refactor `Registration`, `RoomCheckoutRequest`, `RoomTransferRequest`, `ResidencyRecord` lần lượt, không đổi đồng thời cả luồng tiền và chuyển giường trong một bước lớn.
3. Refactor `CheckInRecord.student` thành truy vấn qua `registration.student`; phòng đọc qua `bed.room` bất biến, giữ ghi cột phòng/sinh viên legacy để rollback.
4. Đổi nơi ghi để chụp snapshot đúng thời điểm. Luồng chuyển phòng phải giữ thứ tự khóa, giải phóng giường cũ, nhận giường mới, ghi lịch sử rồi tạo biên bản nhận phòng mới.
5. Cập nhật so sánh/quyền sở hữu và DTO dùng snapshot lịch sử; không thay bằng dữ liệu hiện tại nếu trước đây endpoint trả lịch sử.

### P3 — Repository, JPQL, Criteria và hiệu năng

- Sửa derived query đang dùng field bị bỏ. Ví dụ `RoomRepository.findByBuilding_Id...` chuyển sang `findByFloor_Building_Id...`; các filter điện nước dùng `bill.room.id`.
- `CheckInRecordRepository`: các phương thức `findFirstByStudent_Id…` (theo trạng thái, theo loại, theo loại + thời gian) đổi thành `findFirstByRegistration_Student_Id…`; `findFirstByStudent_IdAndRoom_Id…` đổi thành `…Registration_Student_IdAndBed_Room_Id…`. `CheckInRecordFactory.findBaseRegistration` và `RoomTransferRequestService` đang dùng các phương thức này nên phải sửa cùng lúc.
- Tìm cả JPQL, Criteria `root.get("building")`, `root.get("student")`, `Sort`, `@EntityGraph`, specifications, projection, constructor DTO và method reference. Compile không phát hiện hết tên thuộc tính trong chuỗi.
- Với snapshot, query scalar qua embedded path, ví dụ `registration.locationSnapshot.buildingId`; truy vấn phòng/tòa hiện tại phải dùng association qua bed/room/floor theo ngữ nghĩa endpoint.
- `RegistrationRepository.countOccupyingByCampaign` đang group theo `registration.building.id`: chuyển sang ID snapshot nếu đếm suất theo vị trí lúc đăng ký, không tự chuyển sang vị trí hiện tại của giường.
- Rà các implicit INNER JOIN khi quan hệ nullable; dùng LEFT JOIN theo nhu cầu và giữ kết quả phân trang/count.
- Fetch trong transaction hoặc dùng projection/fetch plan phù hợp vì OSIV đang tắt. Đo N+1; không bật EAGER toàn cục, không mở OSIV để che lỗi.
- Giữ native query dùng cột cũ nếu schema chưa thay đổi. Giữ khóa pessimistic, `@Version`, idempotency webhook và phát sự kiện sau commit.

### P4 — Migration và phát hành

1. Không xóa cột/FK cũ trong bản đầu. Mapping một cột thành snapshot scalar không yêu cầu xóa FK vật lý đang bảo vệ dữ liệu.
2. Chuẩn bị SQL migration có thể chạy lặp lại, preflight truy vấn chỉ đọc, đối chiếu metadata, backup và rollback. Không chạy seed reset trên dữ liệu đang dùng.
3. Dùng PostgreSQL clone/local để chạy migration và smoke test trước. Trong đợt triển khai đã chuẩn bị schema, đặt `JPA_DDL_AUTO=validate`, `SQL_INIT_MODE=never`; không để `ddl-auto=update` tự quyết định thay đổi schema.
4. Bản rollback phải đọc được các cột cũ được tiếp tục duy trì. Nếu bổ sung tên snapshot, giữ tương thích ngược cho bản ghi cũ không có tên.
5. Chỉ dọn cột/FK dư ở một migration sau, khi xác nhận không còn consumer đọc và có quyết định riêng. Plan này không yêu cầu phá đồ thị FK thành cây.

## 7. Danh sách code cần rà

Đường dẫn dưới đây tính từ `smart-dormitory-management-system-server/src/main/java/fit/se/smartdormitorymanagementsystemserver/`.

| Phần | File/nhóm trọng tâm |
|---|---|
| Entity | 9 model tại mục 4; thêm `models/embeddable/LocationSnapshot.java` |
| Cơ sở vật chất | `service/RoomService.java`, `service/AssetService.java`, `service/importing/FacilityImportService.java`, `repository/RoomRepository.java`, `repository/AdminDashboardQueryRepository.java` |
| Đăng ký | `service/RegistrationService.java`, `service/RegistrationCampaignService.java`, `service/payment/RegistrationPaymentService.java`, `repository/RegistrationRepository.java`; tìm thêm các lớp xử lý đại diện phòng theo tên thực tế |
| Nhận/chuyển/trả phòng | `service/CheckInService.java`, `service/CheckInRecordFactory.java`, `service/RoomTransferRequestService.java`, `service/RoomCheckoutRequestService.java`, `service/ResidencyRecordService.java`, `service/StudentResidencyResolver.java`, `service/StudentPlacement.java` |
| Điện nước | `service/RoomUtilityService.java`, `service/roomutility/*`, repository của report/violation/discipline/bill |
| DTO | Các factory `from(...)`, `of(...)` trong `dto/facility`, `dto/registration`, `dto/checkin`, `dto/roomtransfer`, `dto/roomcheckout`, `dto/residency`, `dto/roomutility` theo file thực tế; không giả định có mapper riêng |
| Persistence/khởi tạo | `common/persistence/EntityReferenceResolver.java`, initializer, seed SQL, script đối chiếu quan hệ, import/export dữ liệu |

Đây là danh sách rà soát, không khẳng định mọi file đều cần sửa. Khi thực hiện phải tìm tất cả chỗ đọc/ghi từng field trong mục 4 và kiểm tra cả tên thuộc tính dạng chuỗi.

## 8. Kiểm chứng và tiêu chí hoàn thành

- Compile backend từ thư mục server bằng `./mvnw.cmd -DskipTests compile`; đây chỉ là compile, không ghi là đã test API/database.
- Kiểm tra graph từ mapping: 53 entity, đúng allowlist quan hệ; `mappedBy` được gộp đúng; không có association thêm mới chỉ để nối hình; liệt kê vòng còn lại và vai trò nghiệp vụ của chúng.
- Trên DB clone, so sánh trước/sau: số dòng, ID, cột lịch sử, tổng tiền, trạng thái, phân quyền, người thao tác và API response.
- Smoke test: tạo/sửa phòng; cấp/sửa giường; đăng ký và tính quota; thanh toán/retry/webhook trùng/đến muộn; nhận phòng thường và sau chuyển; trả phòng/hoàn tiền; report/violation/discipline; dữ liệu nullable/legacy.
- Đổi tầng/tòa của phòng thử nghiệm sau khi có đơn/biên bản: dữ liệu hiện tại được đọc theo quan hệ mới, lịch sử snapshot phải giữ nguyên.
- Giữ nguyên giới hạn truy cập sinh viên, khóa tranh chấp giường, thứ tự ghi và bảo toàn số tiền. Không dùng snapshot do client gửi mà bỏ bước xác thực server.
- Đo số query và phân trang cho danh sách chính; không phát sinh N+1 hoặc mất bản ghi do join nullable.
- Server đã gỡ test suite theo yêu cầu trước đó: không khôi phục nguyên bộ test cũ theo plan lịch sử. Nếu bổ sung kiểm thử tập trung ở đợt triển khai thì ghi rõ phạm vi; chỉ chạy trong môi trường kiểm thử tách biệt.
- Đồng bộ Figma/manifest sau khi các bước dữ liệu và code đạt; ghi rõ số quan hệ thực tế cuối cùng, không dùng số dự kiến như kết quả đã triển khai.

## 9. Trạng thái thực hiện và bằng chứng

| Hạng mục | Trạng thái |
|---|---|
| P0 — danh mục, audit dữ liệu, clone | Hoàn tất; sai lệch phòng–giường, chủ sở hữu, snapshot, IoT và metadata = 0. |
| P1 — 4 association cơ sở vật chất/điện nước | Hoàn tất trong commit `fa0a3da`. |
| P2 — 20 association còn lại | Hoàn tất: snapshot tòa/tầng, phòng qua giường, chủ nhận phòng qua đơn gốc. |
| P3 — query, DTO, quyền và fetch | Hoàn tất; khớp 109 association sau tinh gọn + 4 quan hệ người xử lý = 113 association sở hữu; cùng 2 kế thừa thành 115 quan hệ đích hiện tại. |
| P4 — kiểm tra phát hành, rollback | Hoàn tất công cụ và kiểm chứng cục bộ; giữ cột/FK cũ, thêm migration 4 FK người xử lý ở mục 10. Chưa deploy. |

- 53 entity còn nguyên, bỏ đủ 24 association theo danh sách mục 4.
- 24 test qua trên H2; 26 test qua trên PostgreSQL 18.3 (24 test chính + 1 clone read-only + 1 test khởi động migration trước Hibernate). Toàn bộ repository, đường dẫn AI, 10 mappedBy và 7 response record được kiểm tra.
- Đã chạy luồng duyệt đăng ký → nhận phòng → hoàn tất chuyển phòng → trả phòng bằng service và repository thật; kiểm tra lịch sử, giường, chủ sở hữu, tính lặp lại và giữ nguyên tiền.
- Clone hiện có 30 phòng, 9 tầng, 3 đăng ký, 1 nhận phòng, 1 cư trú, 150 FK; luồng chuyển/trả phòng và điện nước dùng fixture vì clone không có những chứng từ này.
- Không sửa Figma, không push/merge main, không thay đổi PostgreSQL nguồn. Không xác nhận E2E ngân hàng, gửi thông báo hoặc toàn bộ web/mobile.

Tài liệu triển khai và lệnh kiểm tra: [ENTITY_RELATIONSHIP_SIMPLIFICATION.md](ENTITY_RELATIONSHIP_SIMPLIFICATION.md). Danh mục phản ánh code đã biên dịch: [ENTITY_RELATIONSHIP_SIMPLIFICATION_MANIFEST.json](ENTITY_RELATIONSHIP_SIMPLIFICATION_MANIFEST.json).

## 10. Bổ sung quan hệ người xử lý theo yêu cầu tiếp theo

- Thêm `processedByUser: User` vào `Registration`, `RoomTransferRequest`, `RoomCheckoutRequest`, `SupportMaintenanceRequest`. Mỗi yêu cầu có 0..1 người xử lý chính gần nhất; một User có thể xử lý nhiều yêu cầu. User bao quát Employee và admin.
- Giữ `processedBy` làm username snapshot cho API và lịch sử, cập nhật hai giá trị đồng thời qua `recordProcessing`. Actor phải là EMPLOYEE/ADMIN lấy từ phiên đăng nhập. SePay tự duyệt giữ nhãn `sepay`, FK null.
- Chỉ thêm bốn association một chiều LAZY, không cascade hoặc collection ngược. Không khôi phục 24 association dư, không nối thêm toàn bộ field audit.
- Đích sau cập nhật là **53 entity, 113 association sở hữu + 2 kế thừa = 115 quan hệ**; 10 field mappedBy không đếm thành quan hệ độc lập. Danh mục compile khớp chính xác danh mục đích và 10 mappedBy trỏ đúng association.
- Migration `2026_11_03_request_processors.sql` thêm 4 cột nullable, FK và index. Đã chạy lặp lại hai lần trên clone; cần chạy trên môi trường triển khai trước khi bật bản mới với `validate`. Chưa chạy trên PostgreSQL nguồn.
- Dữ liệu cũ chỉ có username giữ FK null, không tự suy đoán danh tính từ username hiện tại. Rollback code giữ các cột thêm mới và snapshot cũ.

Chi tiết: [REQUEST_PROCESSOR_RELATIONSHIPS.md](REQUEST_PROCESSOR_RELATIONSHIPS.md).

## 11. Kiểm chứng trước deploy

Đã kiểm tra và sửa runner migration production để không tách sai khối PostgreSQL DO theo dấu chấm phẩy. Script mới có chỉ thị `-- @statement-separator: EOF`; các script thường giữ cách chạy cũ. Test dùng đúng SchemaMigrationConfig và EntityManagerFactory trong Spring context đã qua trên clone mới: tự áp schema trước Hibernate validate và chạy lại không lỗi.

Khi deploy, giữ SCHEMA_MIGRATIONS_ENABLED=true, JPA_DDL_AUTO=validate, SQL_INIT_MODE=never và quyền DDL cho tài khoản chạy migration; hoặc áp migration trước bằng tài khoản quản trị. Chưa deploy hay kiểm tra health trên môi trường production bên ngoài.

## 12. Thay thế schema tương thích bằng schema sạch và seed mặc định

Theo yêu cầu tiếp theo, không giữ 12 cột legacy nữa. Đã bỏ chúng khỏi 9 model, bỏ callback và query đồng bộ, sửa seed phòng. Các hướng dẫn giữ cột/rollback chỉ đổi artifact ở các phần trước là mốc thiết kế cũ; sau reset phải dùng backup/schema tương thích để rollback.

Giữ các snapshot building/floor lịch sử và bổ sung 12 FK để không mất tham chiếu. Quan hệ người xử lý vẫn giữ 4 FK. Các association object không đổi thêm: 53 entity, 113 association + 2 kế thừa = 115.

Đã chuẩn bị Reset-PostgresWithSeeds.ps1 và PostgresSeedReset: dry-run mặc định chỉ đọc, target phải xác nhận chính xác, backend phải dừng, backup bắt buộc trước apply. Tạo lại 68 bảng theo model và nạp seed.sql + seed_facilities.sql + seed_relationship_defaults.sql trong một transaction. Không reset MongoDB/Redis hoặc CASCADE sang schema ngoài; bảng không thuộc model khiến từ chối.

Đã thử reset localhost hai lần thành công, nạp đúng 210 sinh viên, 420 liên hệ, 30 phòng và 2 nhân viên; tài khoản/mật khẩu seed dùng được. 27 test PostgreSQL và 24 test H2 qua. Thử phụ thuộc FK từ schema ngoài đã chặn reset, rollback giữ nguyên 210 sinh viên và bản ghi ngoài phạm vi.

Database nguồn đã được reset theo yêu cầu rõ ràng của người dùng ngày 03/11/2026, sau backup mới. Đã xác nhận Hibernate validate cho 53 entity, 210 sinh viên/420 liên hệ/30 phòng/2 nhân viên/0 đăng ký, 142 FK; audit schema và password seed đều qua. Workspace .env đã đặt validate/never để BE khởi động không xóa seed. Người dùng sẽ tự chạy BE sau reset. Chi tiết: [POSTGRES_CLEAN_RESET.md](POSTGRES_CLEAN_RESET.md).

## 13. Khắc phục thiếu seed IoT

Đã khôi phục đúng 30 thiết bị từ backup trước reset, nối lại room_id theo mã phòng mới và giữ cấu hình cũ. Seed cơ sở vật chất hiện bao gồm 30 thiết bị; reset xác minh số lượng này. IotDeviceService chỉ bổ sung thiết bị còn thiếu và liên kết phòng thiếu, không ghi đè cấu hình/lastPingAt khi BE khởi động. Không reset lại nguồn trong bước sửa này.
