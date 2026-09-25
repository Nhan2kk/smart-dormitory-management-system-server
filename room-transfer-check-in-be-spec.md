# ĐẶC TẢ BE: BƯỚC NHẬN PHÒNG (CHECK-IN) SAU KHI CHUYỂN PHÒNG

> **Đối tượng đọc:** dev backend (`smart-dormitory-management-system-server`).
> **Bổ sung cho:** `quy-trinh-chuyen-phong.md` (mục 3, 7) và `STUDENT_FLOWS_FE_INTEGRATION.md` (mục 5, 6).
> **Trạng thái:** thiết kế — chưa hiện thực. Mọi tên class/method bên dưới đã đối chiếu với code hiện tại
> (`RoomTransferRequestService`, `CheckInService`, `CheckInRecord`, `RoomCheckoutRequestService`).

## 1. Vấn đề & mục tiêu

Hiện tại khi chuyển phòng hoàn tất, `RoomTransferRequestService.completeTransfer()` chỉ đổi giường
(cũ → `AVAILABLE`, mới → `OCCUPIED`), cập nhật `Student.roomNumber` và ghi `ResidencyRecord` loại
`ROOM_TRANSFER`. **Sinh viên không có bước kiểm tra tài sản ở phòng mới** — trong khi đăng ký mới thì có
(`Registration.pay` → `CheckInRecord` `PENDING`).

Hệ quả nếu không có bước này:

- Không có mốc ghi nhận tình trạng ban đầu của tài sản phòng mới → sau này khi chuyển tiếp/trả phòng, BQL
  kiểm tra tài sản và tính đền bù (`inspectAssets`, `RoomCheckoutRequest.extraCharges`) mà **sinh viên không
  có bằng chứng** là hư hỏng có từ trước.
- Hai luồng vào phòng (đăng ký mới / chuyển phòng) xử lý không nhất quán.

**Mục tiêu:** sau khi chuyển phòng hoàn tất, sinh viên phải nhận phòng mới bằng đúng quy trình check-in hiện
có (tick từng tài sản `ok`/`issue` + ảnh + ký xác nhận), tái sử dụng tối đa code và API đã có.

## 2. Các quyết định thiết kế

| # | Quyết định | Lý do |
|---|---|---|
| D1 | Tái sử dụng `CheckInRecord` + `CheckInAssetEvaluation`, thêm cột `check_in_type` (`REGISTRATION` / `ROOM_TRANSFER`). **Không** tạo entity mới | FE (`/student/check-in`) và toàn bộ API check-in dùng lại nguyên, không thêm endpoint |
| D2 | Biên bản check-in được **tạo ngay tại `completeTransfer()`**, sau `recordRoomTransfer(...)` | `completeTransfer` là điểm duy nhất đổi giường thật (gọi từ `approve`, `syncSettlement`, `forceComplete`) → check-in luôn sinh đúng 1 lần, đúng lúc sinh viên được chuyển |
| D3 | Đổi giường **vẫn xảy ra trước** check-in (sinh viên chuyển rồi mới nhận phòng) | Giống hệt luồng đăng ký: `pay` → giường `OCCUPIED` → check-in `PENDING`. Không dùng `RESERVED` thêm 1 pha nữa |
| D4 | Phòng **cũ** vẫn do BQL kiểm tra lúc `approve` (không đổi). Phòng **mới** do sinh viên tự kiểm tra lúc check-in | Hai đầu của cuộc chuyển đều có biên bản tình trạng tài sản |
| D5 | Sự cố báo lúc check-in chuyển phòng → tự sinh `SupportMaintenanceRequest` `source = check_in` (như hiện tại). Sinh viên **không chịu phí** (BE đã chặn `costResponsibility = student` với `source = check_in`) | Không cần code mới ở nhánh này |
| D6 | Cho phép sinh viên báo sự cố → gửi yêu cầu chuyển phòng tiếp từ chính check-in này (API `POST /student/check-in/{id}/room-transfer-request` sẵn có) | Nhất quán với check-in đăng ký mới |
| D7 | Khi còn check-in `ROOM_TRANSFER` `PENDING` chưa khoá → **chặn** tạo yêu cầu chuyển phòng thường (`POST /student/room-transfer-requests`) | Xem mục 5.4 — tránh sinh viên chuyển tiếp mà chưa ghi nhận sự cố phòng vừa nhận |
| D8 | Check-in chuyển phòng **không** tính lại tiền phòng/cọc và **không** đụng công thức prorate | Xem mục 5.3 — cần lọc theo `check_in_type` để không phá công thức |

## 3. Luồng mới

```
Yêu cầu chuyển phòng
   │
   ├─ approve (không phát sinh khoản nào) ──────────────┐
   ├─ syncSettlement (đã nộp đủ + đã hoàn trả xong) ────┼──► completeTransfer(request)
   └─ force-complete (BQL) ─────────────────────────────┘        │
                                                                 ▼
                                    1. giường cũ AVAILABLE, giường mới OCCUPIED
                                    2. Student.roomNumber = phòng mới
                                    3. ResidencyRecord (ROOM_TRANSFER)
                                    4. ★ MỚI: tạo CheckInRecord(type=ROOM_TRANSFER, PENDING)
                                             + 1 CheckInAssetEvaluation(UNCHECKED)/tài sản phòng MỚI
                                                                 │
                                                                 ▼
                          Sinh viên vào /student/check-in  (GET /student/check-in → biên bản mới)
                                                                 │
                       ┌─────────────────────────────────────────┴──────────────────────┐
                Tick hết ok/issue + ký                                Có ≥1 tài sản issue
                POST .../submit                                       POST .../room-transfer-request
                       │                                                       │
        COMPLETED, khoá biên bản;                          Biên bản bị khoá (lockedAt), sinh yêu cầu
        mỗi issue → SupportMaintenanceRequest              chuyển phòng mới (originCheckInId = biên bản này)
        (source=check_in)                                  → quay lại đầu luồng
```

Các nhánh KHÔNG tạo check-in: `reject`, `expired` (chưa đổi giường), yêu cầu vẫn `pending` / `awaiting_settlement`.

## 4. Thay đổi dữ liệu

### 4.1 Entity `CheckInRecord`

Thêm:

```java
@Enumerated(EnumType.STRING)
@Column(name = "check_in_type", nullable = false, length = 20)
private CheckInType checkInType = CheckInType.REGISTRATION;

/** Chỉ có giá trị khi checkInType = ROOM_TRANSFER. Unique: 1 yêu cầu chuyển phòng ↔ tối đa 1 biên bản. */
@Column(name = "room_transfer_request_id", length = 40)
private String roomTransferRequestId;
```

`enums/CheckInType.java`: `REGISTRATION`, `ROOM_TRANSFER`.

Các field còn lại của biên bản chuyển phòng:

| Field | Giá trị |
|---|---|
| `registration` (NOT NULL) | Đăng ký gốc của kỳ ở — lấy từ biên bản `REGISTRATION` mới nhất của sinh viên (`getRegistration()`); fallback `RegistrationRepository.findFirstByStudentIdOrderByCreatedAtDesc`. Cả hai đều không có → **không** tạo check-in, log `WARN`, **không** làm hỏng việc chuyển phòng (giường đã đổi) |
| `studentId` | `request.getStudentId()` |
| `room` / `bed` | `request.getDesiredRoom()` / `request.getDesiredBed()` |
| `expectedCheckInDate` | hôm nay (sinh viên đã chuyển ngay; khác đăng ký mới là "ngày mai") |
| `stayStartDate` | hôm nay — **chỉ để hiển thị**, không dùng cho prorate (xem 5.3) |
| `status` | `PENDING` |
| `initialElectricity` / `initialWater` / `depositPaid` | `null` (chưa có nghiệp vụ ghi chỉ số/cọc — không đổi so với hiện tại) |
| `assetEvaluations` | 1 dòng `UNCHECKED` cho mỗi `Asset` của phòng mới (`assetRepository.findByRoomId`) |

### 4.2 Repository

`CheckInRecordRepository` — thêm:

```java
Optional<CheckInRecord> findFirstByStudentIdAndCheckInTypeAndStatusOrderByCreatedAtDesc(
        String studentId, CheckInType type, CheckInStatus status);

boolean existsByRoomTransferRequestId(String roomTransferRequestId);

Optional<CheckInRecord> findByRoomTransferRequestId(String roomTransferRequestId);

boolean existsByStudentIdAndCheckInTypeAndStatusAndLockedAtIsNull(
        String studentId, CheckInType type, CheckInStatus status);
```

Xoá `findByRegistrationId(String)` (đang **không có nơi nào gọi**) — sau thay đổi này 1 `registrationId` có thể
ứng với nhiều biên bản, `Optional` sẽ ném `IncorrectResultSizeDataAccessException`.

### 4.3 Migration — `src/main/resources/database/room_transfer_check_in_schema.sql`

> Prod chạy `ddl-auto=validate` → **phải chạy trước khi deploy** (cùng lý do `room_transfer_settlement_schema.sql`).

```sql
ALTER TABLE check_in_records
    ADD COLUMN IF NOT EXISTS check_in_type VARCHAR(20) NOT NULL DEFAULT 'REGISTRATION',
    ADD COLUMN IF NOT EXISTS room_transfer_request_id VARCHAR(40);

ALTER TABLE check_in_records DROP CONSTRAINT IF EXISTS fk_check_in_records_room_transfer_request;
ALTER TABLE check_in_records ADD CONSTRAINT fk_check_in_records_room_transfer_request
    FOREIGN KEY (room_transfer_request_id) REFERENCES room_transfer_requests (id);

-- Idempotency: 1 yêu cầu chuyển phòng chỉ có tối đa 1 biên bản
CREATE UNIQUE INDEX IF NOT EXISTS uq_check_in_records_room_transfer_request
    ON check_in_records (room_transfer_request_id) WHERE room_transfer_request_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_check_in_records_student_type_status
    ON check_in_records (student_id, check_in_type, status);

-- Bẫy đã gặp ở luồng chuyển phòng: CHECK constraint thủ công có thể đã tồn tại trên cột enum.
-- Nới trước để tránh 500 "Lỗi hệ thống" (DataIntegrityViolation) khi insert giá trị mới.
ALTER TABLE check_in_records DROP CONSTRAINT IF EXISTS check_in_records_status_check;
ALTER TABLE check_in_records ADD CONSTRAINT check_in_records_status_check
    CHECK (status IN ('PENDING', 'COMPLETED', 'CANCELLED'));   -- CANCELLED: xem mục 7 (không dùng nếu bỏ mục đó)
ALTER TABLE check_in_records DROP CONSTRAINT IF EXISTS check_in_records_check_in_type_check;
ALTER TABLE check_in_records ADD CONSTRAINT check_in_records_check_in_type_check
    CHECK (check_in_type IN ('REGISTRATION', 'ROOM_TRANSFER'));
```

Dữ liệu cũ tự nhận `check_in_type = 'REGISTRATION'` nhờ `DEFAULT` — không cần backfill.

## 5. Thay đổi logic (theo từng service)

### 5.1 Chỗ gắn: `RoomTransferRequestService.completeTransfer()`

Thêm 1 dòng **sau** `residencyRecordService.recordRoomTransfer(...)`:

```java
checkInFactory.createForRoomTransfer(request);
```

Thứ tự bắt buộc: `SupportMaintenanceRequestService.createFromCheckIn` lấy `residency = findCurrent(...)` để
gán toà/phòng cho yêu cầu bảo trì — phải là hồ sơ **phòng mới**, nên hồ sơ lưu trú phải ghi xong trước khi sinh
viên submit (điều này tự thoả vì check-in chỉ submit sau đó; chỉ cần đảm bảo `recordRoomTransfer` không bị bỏ).

> ⚠ **Vòng phụ thuộc bean:** `CheckInService` đã inject `RoomTransferRequestService`. Nếu inject ngược
> `CheckInService` vào `RoomTransferRequestService` → Spring báo `BeanCurrentlyInCreationException` (constructor
> injection). **Đừng dùng `@Lazy` để né.** Tách phần tạo biên bản ra component riêng chỉ phụ thuộc repository:
>
> ```java
> @Component
> class CheckInRecordFactory {          // deps: CheckInRecordRepository, CheckInAssetEvaluationRepository,
>                                       //       AssetRepository, RegistrationRepository
>     CheckInRecord createForApprovedRegistration(Registration registration);   // chuyển từ CheckInService
>     CheckInRecord createForRoomTransfer(RoomTransferRequest request);         // MỚI
> }
> ```
>
> `CheckInService.createForApprovedRegistration` (đang gọi từ `RegistrationService`) đổi thành ủy quyền sang
> factory hoặc để `RegistrationService` gọi thẳng factory.

`createForRoomTransfer(request)`:

1. `if (repo.existsByRoomTransferRequestId(request.getId())) return existing;` (idempotent — xem 6.3).
2. Xác định `registration` như bảng 4.1; không có → `log.warn` + `return null`.
3. Tạo `CheckInRecord` (type `ROOM_TRANSFER`, `roomTransferRequestId = request.getId()`) + evaluation `UNCHECKED`
   cho từng tài sản phòng mới.
4. Phòng mới không có tài sản nào: vẫn tạo biên bản (sinh viên chỉ cần ký xác nhận). Không tự hoàn tất.

### 5.2 `CheckInService`

| Method | Thay đổi |
|---|---|
| `getMine()` | Không đổi — vẫn `findFirst...StatusOrderByCreatedAtDesc(PENDING)`, biên bản chuyển phòng mới nhất tự lên đầu |
| `updateAssetEvaluation` | Không đổi |
| `submit` | Không đổi (vẫn `ensureNotLocked`, yêu cầu chữ ký, không còn `UNCHECKED`, sinh `SupportMaintenanceRequest` cho từng `ISSUE`) |
| `createRoomTransferRequest` | Không đổi logic. Lưu ý `buildRequest` lấy `current*` từ `findCurrent` = **phòng mới** nên đúng nghĩa "chuyển đi khỏi phòng vừa nhận" |
| `toResponse` | Trả thêm field mới (mục 6.1) |

### 5.3 Sửa 2 query đang giả định "biên bản COMPLETED gần nhất = biên bản đăng ký"

Sau thay đổi, biên bản `ROOM_TRANSFER` cũng có thể là `COMPLETED` gần nhất → **phá 2 chỗ sau nếu không lọc type**:

| Chỗ | Vấn đề nếu không lọc | Sửa |
|---|---|---|
| `RoomTransferRequestService.calculatePriceDifference` (dòng ~618) dùng `checkIn.getStayStartDate()` làm mốc bắt đầu kỳ | Mốc kỳ bị reset về ngày chuyển phòng → `usedPeriod ≈ 0` → chênh lệch giá của lần chuyển thứ 2 bị **tính quá tay** (prorate lại từ đầu kỳ). Đây chính là "giới hạn đã biết" ở mục 5 `quy-trinh-chuyen-phong.md`, nay thành lỗi thật | Dùng `findFirstByStudentIdAndCheckInTypeAndStatusOrderByCreatedAtDesc(studentId, REGISTRATION, COMPLETED)` |
| `RoomCheckoutRequestService.settle` (dòng ~199) đọc `depositPaid` | Biên bản chuyển phòng có `depositPaid = null` → cọc bị coi là 0 dù biên bản đăng ký có cọc | Cùng cách sửa: lọc `REGISTRATION` |

> **Phát hiện kèm theo (chưa nằm trong phạm vi, cần xác nhận riêng):** `calculatePriceDifference` chỉ nhìn biên bản
> `COMPLETED`. Sinh viên chuyển phòng **từ chính biên bản check-in đăng ký** (biên bản bị khoá bằng `lockedAt`
> nhưng `status` vẫn `PENDING`) sẽ không tìm thấy biên bản nào → chênh lệch bị coi là `0`, tức không thu/hoàn
> chênh lệch giá. `stayStartDate` được set lúc tạo biên bản nên bỏ điều kiện `COMPLETED` là đủ để tính đúng.
> Đổi điều này làm thay đổi số tiền thực tế nên đừng gộp lặng lẽ.

### 5.4 Chặn tạo yêu cầu chuyển phòng thường khi chưa nhận phòng mới

Trong `RoomTransferRequestService.create(...)` (**chỉ** đường `POST /student/room-transfer-requests`, không áp cho
`createFromCheckIn`), trước `buildRequest`:

```java
if (checkInRecordRepository.existsByStudentIdAndCheckInTypeAndStatusAndLockedAtIsNull(
        student.getId(), CheckInType.ROOM_TRANSFER, CheckInStatus.PENDING)) {
    throw new ApiException(HttpStatus.CONFLICT,
        "Vui lòng hoàn tất nhận phòng ở phòng mới (kiểm tra tài sản) trước khi tạo yêu cầu chuyển phòng khác");
}
```

Lý do: khi BQL duyệt lần chuyển kế tiếp sẽ kiểm tra tài sản phòng vừa nhận và có thể tính đền bù cho sinh
viên. Nếu sinh viên chưa từng có dịp ghi nhận tình trạng phòng đó thì không công bằng. Đường hợp lệ duy nhất để chuyển sớm
là `POST /student/check-in/{id}/room-transfer-request` (ghi nhận ≥1 sự cố + khoá biên bản).
Chỉ áp cho type `ROOM_TRANSFER` để **không đổi hành vi** của biên bản đăng ký hiện tại.

### 5.5 `GET /management/room-transfer-requests/{id}/asset-checklist` — đối chiếu biên bản nhận phòng

Với mỗi tài sản phòng cũ, trả thêm `checkInBaseline` lấy từ `CheckInAssetEvaluation` của **biên bản gần nhất của
sinh viên tại chính phòng đó** (mọi type, mọi status; không có thì `null`):

```json
{
  "id": "AST-04", "name": "Bàn học", "...": "...(AssetResponse như cũ)",
  "checkInBaseline": {
    "status": "issue",
    "issueType": "damaged",
    "note": "Mặt bàn có vết nứt từ trước",
    "evidence": [ { "id": "...", "name": "...", "url": "..." } ],
    "reportedAt": "2026-09-05T02:00:00Z"
  }
}
```

Không phá tương thích (thêm field). Mục đích: BQL thấy hư hỏng đã được sinh viên báo lúc nhận phòng và **không
tính đền bù** khoản đó. Bước này là chỗ mà biên bản nhận phòng thật sự phát huy tác dụng — nên làm cùng đợt.

## 6. Thay đổi API contract

**Không thêm/xoá endpoint.** Chỉ thêm field vào response (FE hiện tại bỏ qua field lạ nên không breaking).

### 6.1 `CheckInRecordResponse` (`GET /student/check-in`, `PUT .../assets/{assetId}`)

```json
{
  "id": "…", "registrationId": "…", "roomId": "…", "roomCode": "B205", "…": "(giữ nguyên)",
  "checkInType": "room_transfer",
  "roomTransferRequestId": "YCCP-7F3A9B2C",
  "previousLocation": { "building": "Toà A", "floor": "Tầng 2", "room": "A201", "bed": "A201-2" }
}
```

- `checkInType`: `"registration"` | `"room_transfer"` (chữ thường, cùng quy ước với `status`).
- `roomTransferRequestId`, `previousLocation`: `null` khi `checkInType = registration`. `previousLocation` lấy từ
  `current*` của `RoomTransferRequest`.
- `registrationId` **vẫn có giá trị** (đăng ký gốc) cho cả 2 loại — FE không cần đổi.

### 6.2 `RoomTransferRequestResponse` (mọi `GET`, kể cả `approve`/`force-complete`/`mark-refunded`)

```json
{
  "status": "approved",
  "postTransferCheckInId": "3d2b1a0c-…",
  "postTransferCheckInStatus": "pending"
}
```

- Cả 2 field `null` khi yêu cầu chưa `approved` (hoặc data cũ đã hoàn tất trước khi có tính năng này).
- `postTransferCheckInStatus`: `"pending"` | `"completed"` | `"cancelled"`.
- FE dùng để hiện nút **"Nhận phòng mới"** → điều hướng `/student/check-in`.
- Với danh sách phân trang: tra bằng `findByRoomTransferRequestIdIn(ids)` **một lần cho cả trang**, không gọi từng
  yêu cầu (tránh N+1 — `size` tối đa 100).

### 6.3 Idempotency & đồng thời

- `completeTransfer` có thể chạy từ `syncSettlement` — hàm này chạy trong các `GET` (lazy). Hai request đồng thời
  cùng đọc yêu cầu `awaiting_settlement` đã đủ điều kiện có thể cùng gọi `completeTransfer`. Unique index
  `uq_check_in_records_room_transfer_request` + `existsBy...` chặn trùng biên bản.
- Lưu ý: cùng race đó **hiện đã** có thể tạo 2 `ResidencyRecord` trùng (không thuộc phạm vi này). Nên xem xét
  `@Lock(PESSIMISTIC_WRITE)` cho lần `findById` trong `syncSettlement`.

## 7. Trường hợp biên và quy tắc vòng đời

| Tình huống | Hành vi |
|---|---|
| `approve` không phát sinh khoản nào | Đổi giường + tạo check-in ngay trong response `approve` |
| `awaiting_settlement` → đã nộp đủ hoá đơn (`POST /student/bills/{id}/payment`) | `syncSettlement` → `completeTransfer` → tạo check-in |
| `awaiting_settlement` → BQL `force-complete` | Đổi giường + tạo check-in (hoá đơn còn nợ vẫn giữ như cũ) |
| `expired` / `rejected` | Không đổi giường, **không** tạo check-in |
| Sinh viên chưa nhận phòng mà gọi `POST /student/room-transfer-requests` | `409` theo 5.4 |
| Sinh viên chuyển phòng từ check-in chuyển phòng (chuỗi A → B → C) | Biên bản B bị khoá; khi yêu cầu B→C hoàn tất, tạo biên bản C. Biên bản B để `PENDING`+khoá là chấp nhận được (`getMine` lấy biên bản `PENDING` **mới nhất** nên C lên đầu) |
| Sinh viên gửi yêu cầu **trả phòng** khi còn biên bản chuyển phòng `PENDING` | Vẫn cho phép. **Khuyến nghị:** khi `RoomCheckoutRequest.approve` thành công, đóng mọi biên bản `PENDING` của sinh viên bằng `CheckInStatus.CANCELLED` (thêm enum + đã nới CHECK ở 4.3) để `GET /student/check-in` không trả biên bản "ma". Nếu không làm mục này thì bỏ `'CANCELLED'` khỏi constraint và `postTransferCheckInStatus` |
| Sinh viên không bao giờ submit check-in | Biên bản treo `PENDING`. Chưa có hạn (giống check-in đăng ký hiện tại). Xem câu hỏi mở Q1 |
| Đổi `Asset` của phòng mới sau khi biên bản đã tạo | Không đồng bộ ngược — biên bản chỉ phản ánh tài sản tại thời điểm tạo (giống check-in đăng ký) |

## 8. Cấu hình & thông báo

- Không thêm config bắt buộc.
- Nếu đã có `NOTIFICATION_BACKEND.md` triển khai thì gắn 1 thông báo cho sinh viên khi tạo biên bản:
  *"Bạn đã chuyển sang phòng {roomCode}. Vui lòng kiểm tra tài sản và xác nhận nhận phòng."* (hiện quy trình chuyển
  phòng chưa có thông báo tự động — `quy-trinh-chuyen-phong.md` mục 8.4 — nên đây là tuỳ chọn).

## 9. Checklist test

**Tạo biên bản**
- [ ] `approve` không khoản phát sinh → response `status=approved` + `postTransferCheckInStatus=pending`; DB có 1 `CheckInRecord` type `ROOM_TRANSFER`, room/bed = phòng/giường **mới**, N evaluation `UNCHECKED` (N = số tài sản phòng mới).
- [ ] `approve` có hoá đơn → **chưa** có check-in; thanh toán hoá đơn cuối → có đúng 1 check-in.
- [ ] `approve` chỉ có `refundAmount` chưa xác nhận → chưa có check-in; `mark-refunded` → có check-in.
- [ ] `force-complete` → có check-in.
- [ ] `reject`, `expired` → không có check-in.
- [ ] Gọi `completeTransfer` 2 lần (mô phỏng race) → vẫn chỉ 1 check-in, không 500.
- [ ] Phòng mới không có tài sản → vẫn có biên bản, submit chỉ cần ký.

**Nhận phòng**
- [ ] `GET /student/check-in` trả biên bản mới với `checkInType=room_transfer`, `previousLocation` đúng, `registrationId` khác `null`.
- [ ] Submit khi còn `unchecked` → `400`; thiếu chữ ký → `400`; submit lần 2 → `409`.
- [ ] Có `issue` + submit → sinh `SupportMaintenanceRequest` `source=check_in`, `building/room` = **phòng mới**.
- [ ] `repair` yêu cầu đó với `costResponsibility=student` → `400`.
- [ ] Có `issue` + `POST .../room-transfer-request` → biên bản khoá, sau đó `assets/{id}` và `submit` đều `409`.

**Tác động lên code cũ**
- [ ] Chuyển phòng lần 2 (sau khi đã có biên bản `ROOM_TRANSFER` `COMPLETED`): `priceDifferenceAmount`/`refundAmount` vẫn prorate theo `stayStartDate` của biên bản **đăng ký**, không reset.
- [ ] Trả phòng sau khi chuyển phòng: `depositAmount` lấy từ biên bản đăng ký, không bị 0.
- [ ] `POST /student/room-transfer-requests` khi có biên bản `ROOM_TRANSFER` `PENDING` chưa khoá → `409`; qua `POST .../check-in/{id}/room-transfer-request` → `200`.
- [ ] Sinh viên đăng ký mới (luồng cũ) → hành vi không đổi, `checkInType=registration`, không bị chặn bởi 5.4.
- [ ] `asset-checklist` trả `checkInBaseline` đúng cho tài sản sinh viên đã báo `issue`; `null` khi chưa có biên bản.
- [ ] Khởi động app không lỗi vòng phụ thuộc bean.

**Migration**
- [ ] Chạy `room_transfer_check_in_schema.sql` lên DB prod-like (`ddl-auto=validate`) → app khởi động được; biên bản cũ có `check_in_type='REGISTRATION'`.
- [ ] Insert biên bản `ROOM_TRANSFER` không dính CHECK constraint.

## 10. Thứ tự hiện thực đề xuất

1. Migration SQL + `CheckInType` + 2 cột mới trên `CheckInRecord` + repository (mục 4).
2. Tách `CheckInRecordFactory`, chuyển `createForApprovedRegistration` sang đó (mục 5.1, chỉ refactor, chạy lại test đăng ký).
3. `createForRoomTransfer` + gắn vào `completeTransfer` (5.1).
4. Sửa 2 query lọc `REGISTRATION` (5.3) — **làm cùng đợt với bước 3**, tách ra sẽ có cửa sổ sai số tiền.
5. Field mới ở 2 response (mục 6).
6. Chặn 5.4 và `checkInBaseline` 5.5.
7. (Tuỳ chọn) `CANCELLED` khi trả phòng (mục 7), thông báo (mục 8).

## 11. Câu hỏi mở (cần chốt trước khi code)

- **Q1 — Hạn nhận phòng:** có cần hạn (vd 3 ngày, `app.check-in.room-transfer-deadline-days`) sau đó tự chốt biên bản
  (tài sản `unchecked` coi là `ok`, `hasSignature=false`, kiểu lazy-check ở `GET` như các hạn khác) không? Không có
  hạn thì sinh viên có thể trì hoãn vô thời hạn và biên bản mất giá trị làm bằng chứng. Khuyến nghị: **có**, nhưng
  đây là thay đổi nghiệp vụ nên cần chủ dự án xác nhận.
- **Q2 — Chặn 5.4 cho cả biên bản đăng ký?** Hiện đề xuất chỉ áp cho `ROOM_TRANSFER` để không đổi hành vi cũ.
- **Q3 — Sửa `COMPLETED` trong `calculatePriceDifference`** (phát hiện kèm ở 5.3) — có sửa ngay không, vì thay đổi số tiền thu/hoàn thực tế.
- **Q4 — Chỉ số điện/nước đầu kỳ của phòng mới:** hiện `initialElectricity/initialWater` luôn `null` ở cả luồng đăng ký;
  luồng này giữ nguyên. Nếu về sau lấy từ IoT thì cần chốt thời điểm chốt số (lúc tạo biên bản hay lúc submit).
