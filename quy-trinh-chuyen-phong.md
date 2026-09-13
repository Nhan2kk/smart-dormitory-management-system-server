# QUY TRÌNH CHUẨN: XỬ LÝ YÊU CẦU CHUYỂN PHÒNG / CHUYỂN GIƯỜNG

> **(Cập nhật 2026-09-12)** Bổ sung bước kiểm tra tài sản + đền bù hư hao và gating "tất toán xong
> mới hoàn tất" khi có chênh lệch giá/đền bù, hạn thanh toán 3 ngày. Đã triển khai đầy đủ trong code
> (`RoomTransferRequestService`, `Bill`, `RoomTransferAssetEvaluation`). Bỏ toàn bộ phần tiền cọc —
> hệ thống hiện không có cơ chế cọc đang hoạt động (xem mục 10).
>
> **⚠ Trước khi deploy production**: môi trường prod dùng Hibernate `spring.jpa.hibernate.ddl-auto=validate`
> (không tự tạo bảng như dev), nên phải chạy
> `src/main/resources/database/room_transfer_settlement_schema.sql` trên PostgreSQL **trước** khi
> phát hành phiên bản này — migration tạo bảng `room_transfer_asset_evaluations` +
> `room_transfer_asset_evaluation_evidence` và thêm các cột tất toán vào `room_transfer_requests`.
> Thiếu bước này, container backend sẽ crash lúc khởi động với lỗi
> `SchemaManagementException: Schema validation: missing table [room_transfer_asset_evaluation_evidence]`.
>
> **⚠ Bẫy thứ 2 đã gặp thực tế**: 3 cột `bills.bill_type`, `bills.source_type`,
> `room_transfer_requests.status` có sẵn **CHECK constraint** giới hạn cứng giá trị enum hợp lệ
> (tạo thủ công từ trước, không nằm trong script migration nào cũ). Nếu chỉ thêm bảng/cột mà quên
> nới constraint, backend **khởi động bình thường** (qua được bước validate schema) nhưng
> `PUT .../approve` sẽ **500 "Lỗi hệ thống"** ngay khi cố insert `ROOM_TRANSFER_SETTLEMENT` /
> `ROOM_TRANSFER_REQUEST` / `AWAITING_SETTLEMENT` (Postgres từ chối do vi phạm CHECK — Hibernate ném
> `DataIntegrityViolationException`, không phải `ApiException`, nên rơi vào handler chung, không có
> thông báo lỗi rõ ràng). Migration ở trên **đã bao gồm** 3 lệnh `DROP/ADD CONSTRAINT` để nới —
> chạy đủ cả file, đừng chỉ chạy phần `ADD COLUMN`.

## 1. Phạm vi áp dụng
Áp dụng cho yêu cầu **chuyển sang phòng khác** của sinh viên trong hệ thống (`RoomTransferRequest`)
— gồm cả yêu cầu tạo trực tiếp (`POST /student/room-transfer-requests`) và yêu cầu tạo ngay từ lúc
nhận phòng khi phát hiện tài sản có sự cố (`POST /check-in/{id}/room-transfer-request`, xem
STUDENT_FLOWS_FE_INTEGRATION.md mục 5.4).

> **Chuyển giường trong cùng phòng**: tài liệu gốc dự kiến đây là 1 nhánh tự động, không cần duyệt
> (mục 4 cũ). Trên thực tế **hệ thống hiện tại chưa cài đặt nhánh này** — mọi yêu cầu đổi chỗ ở, kể
> cả đổi giường cùng phòng, đều đi qua `RoomTransferRequest` và cần BQL duyệt như mục 6-7 dưới đây.
> Việc tách riêng 1 luồng tự động cho đổi giường cùng phòng (không cần kiểm tra tài sản/tất toán vì
> cùng giá, rủi ro thấp) là việc **chưa làm**, cần quyết định thêm nếu muốn triển khai.

## 2. Điều kiện tiên quyết trước khi cho gửi yêu cầu
Hệ thống kiểm tra trước khi tạo yêu cầu (`RoomTransferRequestService.buildRequest`):
- Sinh viên phải đang có hồ sơ lưu trú hiệu lực (`ResidencyRecordService.findCurrent`) — nếu không
  có, từ chối tạo yêu cầu.
- Sinh viên **không đang có yêu cầu chuyển phòng nào khác ở trạng thái `pending` hoặc
  `awaiting_settlement`** — tránh chồng yêu cầu, và tránh vừa chờ tất toán vừa mở yêu cầu mới.
- Giường đích còn `AVAILABLE` tại thời điểm tạo yêu cầu (kiểm tra lại 1 lần nữa khi duyệt để tránh
  tranh chấp — mục 8.1).
- Phòng đích phải cùng tòa đã chọn (`desiredRoom.building == desiredBuilding`).

> Giới hạn theo kỳ (vd tối đa 1 lần chuyển phòng/học kỳ) và ràng buộc đối tượng theo giới
> tính/loại phòng dịch vụ **chưa được triển khai** trong code hiện tại — vẫn là việc cần làm nếu
> chính sách yêu cầu.

## 3. Sơ đồ luồng tổng quát

```
Sinh viên tạo yêu cầu (pending)
        │
        ▼
   BQL duyệt? ──── Từ chối ──► rejected (giữ nguyên hồ sơ cũ, báo lý do)
        │ Duyệt
        ▼
Kiểm tra tài sản phòng cũ (mục 6) + tính chênh lệch giá (mục 7)
        │
        ├── Không phát sinh khoản nào ──► HOÀN TẤT NGAY: đổi giường, tạo hồ sơ lưu trú (approved)
        │
        └── SV phải nộp thêm (7.1) và/hoặc KTX phải hoàn trả (7.2)
                   │
                   ▼
        awaiting_settlement (giường đích RESERVED, CHƯA đổi giường thật)
                   │
        ┌──────────┼──────────────────┬───────────────────┐
   Đã nộp đủ hoá   Quá hạn 3 ngày    BQL xác nhận đã     BQL xác nhận hoàn
   đơn (7.1) VÀ    chưa nộp hoá đơn  hoàn trả (7.2) —    tất ngoài quy trình
   đã hoàn trả     (chỉ áp dụng khi  không có hạn xử lý  bất kể tài chính
   xong (7.2)      có hoá đơn)                           (mục 9)
        │                │                     │                     │
        ▼                ▼                     ▼                     ▼
  HOÀN TẤT: đổi   expired: nhả giường   HOÀN TẤT nếu đây    HOÀN TẤT: đổi
  giường thật,     đích về AVAILABLE,   là điều kiện tài    giường ngay, nợ/
  approved         giữ nguyên phòng cũ  chính cuối cùng     hoàn trả còn thiếu
                                        còn thiếu           vẫn giữ nguyên
```

## 4. BQL xử lý yêu cầu (`PUT /management/room-transfer-requests/{id}/approve|reject`)

BQL có 2 lựa chọn khi yêu cầu đang `pending`:

### 4.1. Từ chối (`reject`)
- BQL nhập lý do từ chối (`processedNote`).
- Hồ sơ cũ giữ nguyên, không thay đổi. Giường đích không bị đụng tới (chưa từng bị giữ chỗ ở bước
  `pending`, chỉ được kiểm tra "còn trống" chứ không set trạng thái).
- Trạng thái chuyển `rejected` — kết thúc, không có bước nào tiếp theo.

### 4.2. Duyệt (`approve`)
Duyệt **luôn kèm** bước kiểm tra tài sản phòng cũ (mục 6) trong cùng 1 lần gọi API — không tách
thành 2 bước riêng để tránh BQL duyệt xong rồi quên/không kiểm tra tài sản.

Request:
```json
PUT /management/room-transfer-requests/{id}/approve
{
  "note": "Đã kiểm tra, đồng ý cho chuyển phòng",
  "assetEvaluations": [
    { "assetId": "AST-01", "status": "ok" },
    {
      "assetId": "AST-04",
      "status": "issue",
      "issueType": "damaged",
      "note": "Bàn học bị nứt mặt bàn",
      "evidenceAttachmentIds": ["3d2b1a0c-..."],
      "costAmount": 200000,
      "costResponsibility": "student"
    }
  ],
  "refunded": false
}
```

`refunded` chỉ có ý nghĩa khi hệ thống tính ra phòng mới **rẻ hơn** phòng cũ (mục 5) — xem mục 7.1.

- Tài sản nào **không được nhắc tới** trong `assetEvaluations` mặc định được coi là `"ok"` (không
  hư hao) — BQL chỉ cần khai báo những tài sản có vấn đề, đúng yêu cầu "tick tài sản không hư hao
  là mặc định, chỉ cần xử lý phần hư hao". Danh sách đầy đủ tài sản cần kiểm tra lấy qua
  `GET /management/room-transfer-requests/{id}/asset-checklist` trước khi duyệt.
- Với tài sản `"issue"`: bắt buộc `issueType`; `costResponsibility` là `student` / `dormitory` /
  `none` (mặc định `none` nếu bỏ trống — nghĩa là ghi nhận hư hao nhưng không thu tiền). Chỉ khi
  `costResponsibility = "student"` và `costAmount > 0` mới cộng vào tổng tiền đền bù.
  Cơ chế này **tái sử dụng đúng `CostResponsibility` đã có của luồng Hỗ trợ & bảo trì** — không
  phát minh khái niệm mới.
- Mỗi tài sản `"issue"` được ghi 1 dòng lịch sử bảo trì (`Asset.condition` chuyển sang
  `maintenance`), giống hệt cách `SupportMaintenanceRequestService.markRepaired` đang làm.

## 5. Chênh lệch tiền phòng — cách tính

Hệ thống thanh toán tiền phòng theo mô hình **đóng 1 lần trọn kỳ** khi đăng ký
(`Registration.totalAmount = Room.price (giá/tháng) × số tháng của kỳ`), không phải hoá đơn hàng
tháng. Vì vậy khi chuyển phòng giữa kỳ, chênh lệch được **prorate theo số THÁNG còn lại của kỳ đã
đóng** — (Cập nhật 2026-09-13: đổi từ prorate theo ngày sang theo tháng):

```
totalPeriod = tổng thời hạn đăng ký, tính theo tháng (Registration.pricingPeriod)
usedPeriod  = số tháng đã ở, tính từ CheckInRecord.stayStartDate đến hôm nay (chặn trong [0, totalPeriod])
remainingPeriod = totalPeriod − usedPeriod

oldRoomPrice = Room.price (giá/tháng) của phòng cũ × totalPeriod   (giá phòng cũ cho TOÀN BỘ kỳ)
newRoomPrice = Room.price (giá/tháng) của phòng mới × totalPeriod  (giá phòng mới cho TOÀN BỘ kỳ)
priceDifference = newRoomPrice − oldRoomPrice

Chênh lệch phải thu/hoàn = priceDifference × remainingPeriod ÷ totalPeriod
```

Ví dụ: phòng cũ 1.500.000đ/kỳ 6 tháng, phòng mới 1.700.000đ/kỳ, đã ở 2 tháng (còn lại 4 tháng) →
`priceDifference = 200.000`, `chênh lệch phải thu = 200.000 × 4 / 6 = 133.333,33 → làm tròn 133.333đ`.
Nếu ngược lại (chuyển sang phòng rẻ hơn 200.000đ/kỳ) → kết quả `-133.333,33` → **âm** ⇒ hoàn trả cho
sinh viên 133.333đ (mục 7.2). Làm tròn `HALF_UP` về số nguyên (đồng) ở bước cuối để tránh phát sinh
số lẻ hào khi lên hoá đơn.

- `Chênh lệch > 0` (phòng mới **đắt hơn**): tạo hoá đơn tất toán, SV phải nộp thêm (mục 7).
- `Chênh lệch < 0` (phòng mới **rẻ hơn**): **(Cập nhật 2026-09-13)** không còn bỏ qua như trước —
  hệ thống ghi nhận số tiền KTX phải hoàn trả lại cho sinh viên (`refundAmount = |Chênh lệch|`) và
  yêu cầu BQL xác nhận đã hoàn trả trước khi chuyển phòng được coi là hoàn tất — xem mục 7.1.
- `Chênh lệch = 0`, hoặc không tra được `CheckInRecord`/`Registration` tương ứng (trường hợp hiếm,
  dữ liệu thiếu): không tính chênh lệch (coi như 0) thay vì đoán — tránh thu sai/hoàn sai.
- **Giới hạn đã biết**: công thức trên coi kỳ ở là một khối liên tục duy nhất từ ngày nhận phòng
  đầu tiên; nếu sinh viên đã chuyển phòng nhiều lần trong cùng 1 kỳ, "kỳ" vẫn được tính lại từ
  `stayStartDate` gốc chứ không phải từ lần chuyển gần nhất — đủ dùng cho nghiệp vụ hiện tại nhưng
  nên lưu ý nếu sau này cần chính xác tuyệt đối theo từng lần chuyển.
- **(Bổ sung 2026-09-13)** Công thức trên vốn chỉ chạy lúc BQL duyệt (`approve`), nên trước đó (khi
  yêu cầu còn `pending`) không có cách nào biết trước số tiền. Đã thêm
  `GET /management/room-transfer-requests/{id}/price-preview` (và bản tương ứng phía sinh viên
  `GET /student/room-transfer-requests/{id}/price-preview`) chạy đúng công thức này nhưng chỉ tính
  tạm — không ghi `priceDifferenceAmount`/`refundAmount` vào DB, không tạo `Bill`. Số hiển thị có
  thể lệch với số cuối cùng lúc duyệt nếu `usedPeriod` (số tháng đã ở, tính theo
  `ChronoUnit.MONTHS`) tăng thêm 1 giữa lúc xem trước và lúc duyệt — vì tính theo tháng (không phải
  ngày như bản cũ), số preview ổn định trong suốt 1 tháng, chỉ đổi khi qua mốc tháng mới.
- **(Bổ sung 2026-09-13 — tiếp)** Endpoint trên vẫn cần đã tạo `RoomTransferRequest` (có `id`) mới
  gọi được. Với trường hợp cần xem trước **ngay khi sinh viên đang chọn phòng, chưa tạo yêu cầu**,
  đã thêm thêm `GET /student/room-transfer-requests/price-preview?desiredRoomId=...` — không cần
  `id`, không cần `desiredBedId` (giá tính theo `Room`, không theo giường), BE tự lấy phòng hiện
  tại từ hồ sơ lưu trú của sinh viên đăng nhập. Để tái sử dụng được công thức cho cả 2 endpoint,
  `calculatePriceDifference` đã được refactor để nhận tham số rời (`studentId`, `oldRoom`,
  `newRoom`) thay vì đọc trực tiếp từ entity `RoomTransferRequest`.

## 6. Kiểm tra tài sản phòng cũ & đền bù hư hao

- Danh sách tài sản cần kiểm tra = toàn bộ `Asset` đang gắn với **phòng cũ** (`currentRoom`) —
  không kiểm tra phòng mới (phòng mới do BQL phòng đó tự chịu trách nhiệm bàn giao lúc sinh viên
  tới, không thuộc phạm vi yêu cầu chuyển phòng này).
- Tài sản `"ok"`: chỉ ghi nhận, không có chi phí.
- Tài sản `"issue"`: ghi loại lỗi, mô tả, ảnh minh chứng, chi phí đền bù và bên chịu trách nhiệm —
  xem mục 4.2. Chỉ phần `costResponsibility = student` mới cộng vào hoá đơn đền bù.
- Toàn bộ tài sản `"issue"` được cộng dồn thành **1 hoá đơn duy nhất** "Đền bù tài sản hư hao khi
  chuyển phòng" (không tách từng dòng thành nhiều hoá đơn nhỏ, khác với cách làm hiện tại của trả
  phòng — gộp lại cho sinh viên dễ theo dõi và thanh toán 1 lần).

## 7. Tất toán trước khi hoàn tất

- Nếu **không có** chênh lệch giá cần thu, **không có** đền bù, và **không có** khoản hoàn trả nào
  đang chờ → **hoàn tất ngay lập tức** trong cùng lần gọi `approve`: đổi giường (giường cũ →
  `available`, giường mới → `occupied`), cập nhật `Student.roomNumber`, tạo `ResidencyRecord` loại
  `ROOM_TRANSFER`. Trạng thái yêu cầu: `approved`.
- Ngược lại → **chưa đổi giường**, trạng thái yêu cầu chuyển `awaiting_settlement`, giường đích
  chuyển sang `RESERVED` (giữ chỗ, tái sử dụng đúng cơ chế soft-lock mà hệ thống đã dùng cho giường
  của đăng ký đang chờ thanh toán — `BedStatus.RESERVED`) — không ai khác đặt được giường này trong
  lúc chờ, nhưng phòng cũ của sinh viên **vẫn chưa được giải phóng**. Có 2 lý do độc lập khiến yêu
  cầu rơi vào trạng thái này — xem 7.1 và 7.2, có thể xảy ra **đồng thời** (vd phòng mới rẻ hơn
  nhưng tài sản phòng cũ lại hư hao) — chỉ hoàn tất khi **cả hai** đã được xử lý xong.
  > **Lưu ý field `settlementRequired`**: chỉ `true` khi thực sự **có hoá đơn** cần SV thanh toán
  > (mục 7.1) — nếu yêu cầu rơi vào `awaiting_settlement` **chỉ vì** còn khoản hoàn trả chưa xác
  > nhận (mục 7.2, không có hoá đơn nào), `settlementRequired` vẫn là `false`. Đừng dùng
  > `settlementRequired` để suy ra "yêu cầu có đang chờ xử lý tài chính hay không" — phải kiểm tra
  > cả `refundAmount`/`refundConfirmed` nữa.

### 7.1. Sinh viên phải nộp thêm (chênh lệch dương và/hoặc đền bù)
- Hoá đơn tất toán có hạn thanh toán = thời điểm duyệt + **3 ngày**
  (`app.room-transfer.settlement-deadline-days`, cấu hình được, mặc định 3).
- Sinh viên thanh toán qua `POST /student/bills/{id}/payment` như hoá đơn bình thường. Ngay khi
  **tất cả** hoá đơn tất toán của yêu cầu đó chuyển `paid` (và không còn khoản hoàn trả nào dang dở
  — mục 7.2), hệ thống tự động hoàn tất chuyển phòng ngay trong cùng request thanh toán (đổi giường
  thật, tạo hồ sơ lưu trú) — sinh viên không cần thao tác gì thêm.
- Nếu **quá hạn 3 ngày** mà vẫn còn hoá đơn chưa thanh toán: hệ thống tự chuyển yêu cầu sang
  `expired` (kiểm tra lười — ngay khi có ai đó gọi API đọc yêu cầu này, giống hệt cơ chế đang dùng
  cho hạn thanh toán đăng ký KTX và auto-confirm sửa chữa, **không dùng cron job**), nhả giường
  đích về `available`, giữ nguyên phòng cũ. Sinh viên **không được chuyển phòng** trong trường hợp
  này — đúng yêu cầu ban đầu.

### 7.2. KTX phải hoàn trả (chênh lệch âm) — (Cập nhật 2026-09-13)
Khi phòng mới rẻ hơn phòng cũ, hệ thống tính ra `refundAmount` (số tiền KTX nợ sinh viên) nhưng
**không** tự động chuyển tiền — việc hoàn trả xảy ra ngoài hệ thống (tiền mặt, chuyển khoản), BQL
chỉ cần **xác nhận đã làm xong**:

- Tick sẵn ngay lúc duyệt: gửi `"refunded": true` trong cùng body `approve` (mục 4.2) nếu BQL đã
  chuẩn bị và trả tiền cho sinh viên trước khi bấm duyệt.
- Xác nhận sau (nếu lúc duyệt chưa kịp chuẩn bị tiền):
  ```
  PUT /management/room-transfer-requests/{id}/mark-refunded
  { "note": "Đã chuyển khoản hoàn trả cho sinh viên" }
  ```
  Chỉ dùng được khi yêu cầu đang `awaiting_settlement` và có `refundAmount` chưa xác nhận. `note`
  (nếu có) được **nối thêm** vào `processedNote` sẵn có (dạng `"<note duyệt cũ> | Hoàn trả: <note
  mới>"`), không ghi đè mất note lúc `approve`.
- **Không có hạn xử lý** cho khoản hoàn trả (khác hẳn mục 7.1) — vì đây là tiền KTX nợ sinh viên,
  không hợp lý để tự động "phạt" sinh viên (chuyển `expired`) chỉ vì BQL chưa kịp hoàn tiền. Yêu
  cầu sẽ treo ở `awaiting_settlement` vô thời hạn cho tới khi BQL xác nhận.
- Nếu đây là điều kiện tài chính cuối cùng còn thiếu (không còn hoá đơn nào cần SV thanh toán), xác
  nhận hoàn trả sẽ khiến hệ thống **hoàn tất chuyển phòng ngay lập tức** (đổi giường thật) trong
  cùng request `mark-refunded` — không cần gọi thêm API nào khác.

## 8. Các trường hợp ngoại lệ

### 8.1. Tranh chấp giường (race condition)
`approve()` kiểm tra lại giường đích còn `AVAILABLE` ngay tại thời điểm duyệt — nếu giường đã bị
người khác chiếm giữa lúc tạo yêu cầu và lúc duyệt, trả lỗi cho BQL chọn hướng xử lý khác (không tự
động gợi ý phòng thay thế).

### 8.2. Lỗi hệ thống giữa quá trình xử lý
Toàn bộ bước kiểm tra tài sản + tính chênh lệch + tạo hoá đơn + (nếu hoàn tất ngay) đổi giường được
xử lý trong **1 transaction** — lỗi ở bất kỳ bước nào sẽ rollback toàn bộ, không để lại trạng thái
nửa vời (vd tạo hoá đơn xong nhưng chưa lưu trạng thái yêu cầu).

### 8.3. SLA xử lý
Không có SLA cứng cho việc BQL duyệt/từ chối yêu cầu `pending` trong code hiện tại (khác với hạn 3
ngày tất toán — đây là 2 đồng hồ độc lập). Nếu cần, đây là việc bổ sung sau (nhắc nhở/escalate khi
yêu cầu treo `pending` quá lâu).

### 8.4. Thông báo
Hệ thống hiện **chưa gửi thông báo tự động** (không có push notification) khi duyệt/từ chối/chuyển
`awaiting_settlement`/`expired` — sinh viên và BQL biết trạng thái qua việc tự tra cứu
(`GET /student/room-transfer-requests/{id}` hoặc `GET /management/room-transfer-requests/{id}`).
Đây là khoảng trống nếu cần trải nghiệm chủ động hơn (đã ghi nhận, ngoài phạm vi lần cập nhật này).

## 9. Trường hợp thực tế sinh viên đã chuyển dù chưa tất toán xong

Chặn cứng theo mục 7 là mặc định, nhưng thực tế vận hành có thể phát sinh tình huống BQL cần cho
sinh viên dọn sang phòng mới ngay (phòng cũ hỏng, mâu thuẫn bạn cùng phòng, cần giải phóng phòng
gấp...) dù hoá đơn tất toán chưa thanh toán hoặc đã quá hạn. Thay vì để BQL xử lý "ngoài sổ sách"
(dữ liệu hệ thống lệch khỏi thực tế), có 1 lối thoát **có kiểm soát**:

```
PUT /management/room-transfer-requests/{id}/force-complete
{ "reason": "Phòng cũ hỏng hệ thống điện, cần di dời gấp trước khi tất toán xong" }
```

- Chỉ áp dụng khi yêu cầu đang `awaiting_settlement` hoặc đã `expired`.
- Bắt buộc nhập lý do — ghi lại `forcedCompletionNote/By/At` để có dấu vết audit, không phải lỗ
  hổng ngầm.
- Đổi giường thật ngay lập tức, chuyển trạng thái `approved`.
- **Hoá đơn tất toán chưa thanh toán vẫn giữ nguyên trên hệ thống** dưới tên sinh viên đó — không
  bị xoá hay huỷ. Khoản nợ này tự động được cộng vào lần trả phòng cuối kỳ, vì
  `RoomCheckoutRequestService.settle()` vốn đã cộng dồn **mọi hoá đơn `pending`/`failed`** của sinh
  viên (không phân biệt loại) để tính nợ tồn khi trả phòng — không cần thêm cơ chế theo dõi nợ
  riêng, nợ không bao giờ "biến mất" khỏi hệ thống.
- **Lưu ý riêng cho khoản hoàn trả (mục 7.2)**: nếu `force-complete` được gọi trong khi
  `refundAmount` vẫn chưa được xác nhận, khoản này **không có cơ chế cộng dồn tương tự** như nợ SV
  (vì nó là tiền KTX nợ SV, không nằm trong bảng `Bill`) — chỉ còn `refundConfirmed = false` nằm im
  trên `RoomTransferRequest` đó làm dấu vết để BQL nhớ vẫn còn nợ SV khoản này. Không có cơ chế nhắc
  nhở tự động cho trường hợp này (giống mục 8.4).

## 10. Về tiền cọc

Hệ thống **không có cơ chế tiền cọc đang hoạt động** — trường `CheckInRecord.depositPaid` tồn tại
trong dữ liệu nhưng không có nơi nào trong code từng gán giá trị cho nó (luôn `null`/0 trong thực
tế), chỉ có 1 chỗ đọc (tính nợ khi trả phòng, luôn cộng thêm 0). Toàn bộ thiết kế mục 5-9 ở trên
**không dùng đến tiền cọc** — chênh lệch giá và đền bù tài sản được thu qua `Bill` độc lập, không
trừ/hoàn qua cọc như tài liệu gốc từng đề xuất.

## 11. Lưu vết lịch sử
Mỗi yêu cầu chuyển phòng lưu lại:
- Phòng/giường cũ → phòng/giường mới (`RoomTransferRequest`), thời điểm nộp, người xử lý.
- Từng tài sản đã kiểm tra kèm kết luận, chi phí, bên chịu trách nhiệm (`RoomTransferAssetEvaluation`).
- Hoá đơn tất toán phát sinh và trạng thái thanh toán (`Bill`, `sourceType = roomTransferRequest`).
- Khoản hoàn trả (nếu có) và ai/lúc nào xác nhận đã hoàn trả (`refundAmount`,
  `refundConfirmed/By/At`) — mục 7.2.
- Hồ sơ lưu trú mới (`ResidencyRecord`, loại `ROOM_TRANSFER`) khi hoàn tất.
- Ghi chú xác nhận hoàn tất ngoài quy trình (nếu có) — mục 9.

## 12. Tổng hợp toàn bộ API liên quan

Danh sách đầy đủ — chi tiết body/response từng cái xem `STUDENT_FLOWS_FE_INTEGRATION.md` mục 6.

| Method | Path | Vai trò | Mục |
|---|---|---|---|
| POST | `/student/room-transfer-requests` | Sinh viên | Tạo yêu cầu (mục 2) |
| GET | `/student/room-transfer-requests/me` | Sinh viên | Danh sách của tôi |
| GET | `/{student\|management}/room-transfer-requests/{id}` | Cả 2 | Chi tiết |
| GET | `/student/room-transfer-requests/price-preview?desiredRoomId=` | Sinh viên | Xem trước chênh lệch **trước khi tạo yêu cầu** (mục 5) |
| GET | `/{student\|management}/room-transfer-requests/{id}/price-preview` | Cả 2 | Xem trước chênh lệch khi yêu cầu còn `pending` (mục 5) |
| GET | `/management/room-transfer-requests` | Nhân viên | Danh sách + lọc toàn hệ thống |
| GET | `/management/room-transfer-requests/{id}/asset-checklist` | Nhân viên | Danh sách tài sản phòng cũ cần kiểm tra (mục 4.2) |
| PUT | `/management/room-transfer-requests/{id}/approve` | Nhân viên | Duyệt kèm kiểm tra tài sản + tuỳ chọn xác nhận hoàn trả (mục 4.2, 7.2) |
| PUT | `/management/room-transfer-requests/{id}/reject` | Nhân viên | Từ chối (mục 4.1) |
| PUT | `/management/room-transfer-requests/{id}/mark-refunded` | Nhân viên | Xác nhận hoàn trả sau (mục 7.2) |
| PUT | `/management/room-transfer-requests/{id}/force-complete` | Nhân viên | Hoàn tất ngoài quy trình (mục 9) |
| POST | `/check-in/{id}/room-transfer-request` | Sinh viên | Tạo yêu cầu từ nhận phòng có sự cố (mục 1, xem STUDENT_FLOWS_FE_INTEGRATION.md mục 5.4) |
| POST | `/student/bills/{id}/payment` | Sinh viên | Thanh toán hoá đơn tất toán — dùng chung API hoá đơn, tự đồng bộ hoàn tất (mục 7.1) |
