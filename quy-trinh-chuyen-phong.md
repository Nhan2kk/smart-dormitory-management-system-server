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
        └── Có hoá đơn tất toán (chênh lệch giá và/hoặc đền bù)
                   │
                   ▼
        awaiting_settlement (giường đích RESERVED, CHƯA đổi giường thật)
                   │  hạn thanh toán = thời điểm duyệt + 3 ngày
        ┌──────────┼───────────────────┐
   Thanh toán đủ    Quá hạn chưa      BQL xác nhận hoàn tất
   trước hạn        thanh toán        ngoài quy trình (mục 9)
        │                │                     │
        ▼                ▼                     ▼
  HOÀN TẤT: đổi     expired: nhả giường   HOÀN TẤT: đổi giường ngay,
  giường thật,       đích về AVAILABLE,    nợ tất toán vẫn giữ nguyên,
  approved           giữ nguyên phòng cũ   cấn trừ ở lần trả phòng cuối kỳ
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
  ]
}
```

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
tháng. Vì vậy khi chuyển phòng giữa kỳ, chênh lệch được **prorate theo số ngày còn lại của kỳ đã
đóng**, không tính lại từ đầu:

```
kỳ = ngày bắt đầu ở (CheckInRecord.stayStartDate) → + số tháng (Registration.pricingPeriod)
tổng chênh lệch kỳ = (Giá phòng mới − Giá phòng cũ) × số tháng
Chênh lệch phải thu = tổng chênh lệch kỳ × (số ngày còn lại đến hết kỳ) ÷ (tổng số ngày của kỳ)
```

- Chỉ tính và tạo hoá đơn khi **phòng mới đắt hơn phòng cũ** (`Chênh lệch > 0`). Nếu phòng mới rẻ
  hơn hoặc bằng: **không thu thêm, cũng không giảm trừ/hoàn tiền** — hệ thống không có cơ chế hoàn
  tiền mặt, chỉ có thể trừ vào nợ tồn (không áp dụng cho trường hợp này).
- Nếu không tra được `CheckInRecord`/`Registration` tương ứng (trường hợp hiếm, dữ liệu thiếu):
  không tính chênh lệch (coi như 0) thay vì đoán — tránh thu sai.
- **Giới hạn đã biết**: công thức trên coi kỳ ở là một khối liên tục duy nhất từ ngày nhận phòng
  đầu tiên; nếu sinh viên đã chuyển phòng nhiều lần trong cùng 1 kỳ, "kỳ" vẫn được tính lại từ
  `stayStartDate` gốc chứ không phải từ lần chuyển gần nhất — đủ dùng cho nghiệp vụ hiện tại nhưng
  nên lưu ý nếu sau này cần chính xác tuyệt đối theo từng lần chuyển.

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

- Nếu **không có** chênh lệch giá và **không có** đền bù → **hoàn tất ngay lập tức** trong cùng lần
  gọi `approve`: đổi giường (giường cũ → `available`, giường mới → `occupied`), cập nhật
  `Student.roomNumber`, tạo `ResidencyRecord` loại `ROOM_TRANSFER`. Trạng thái yêu cầu: `approved`.
- Nếu **có** hoá đơn (chênh lệch và/hoặc đền bù) → **chưa đổi giường**. Trạng thái yêu cầu chuyển
  `awaiting_settlement`:
  - Giường đích chuyển sang `RESERVED` (giữ chỗ, tái sử dụng đúng cơ chế soft-lock mà hệ thống đã
    dùng cho giường của đăng ký đang chờ thanh toán — `BedStatus.RESERVED`) — không ai khác đặt
    được giường này trong lúc chờ, nhưng phòng cũ của sinh viên **vẫn chưa được giải phóng**.
  - Hoá đơn tất toán có hạn thanh toán = thời điểm duyệt + **3 ngày**
    (`app.room-transfer.settlement-deadline-days`, cấu hình được, mặc định 3).
  - Sinh viên thanh toán qua `POST /student/bills/{id}/payment` như hoá đơn bình thường. Ngay khi
    **tất cả** hoá đơn tất toán của yêu cầu đó chuyển `paid`, hệ thống tự động hoàn tất chuyển
    phòng ngay trong cùng request thanh toán (đổi giường thật, tạo hồ sơ lưu trú) — sinh viên không
    cần thao tác gì thêm.
  - Nếu **quá hạn 3 ngày** mà vẫn còn hoá đơn chưa thanh toán: hệ thống tự chuyển yêu cầu sang
    `expired` (kiểm tra lười — ngay khi có ai đó gọi API đọc yêu cầu này, giống hệt cơ chế đang
    dùng cho hạn thanh toán đăng ký KTX và auto-confirm sửa chữa, **không dùng cron job**), nhả
    giường đích về `available`, giữ nguyên phòng cũ. Sinh viên **không được chuyển phòng** trong
    trường hợp này — đúng yêu cầu ban đầu.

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
- Hồ sơ lưu trú mới (`ResidencyRecord`, loại `ROOM_TRANSFER`) khi hoàn tất.
- Ghi chú xác nhận hoàn tất ngoài quy trình (nếu có) — mục 9.
