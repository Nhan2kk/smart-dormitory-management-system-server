# ĐẶC TẢ BE: BẮT BUỘC CHỨNG TỪ HOÀN TRẢ KHI PHÊ DUYỆT CHUYỂN PHÒNG

> **Đối tượng đọc:** dev backend (`smart-dormitory-management-system-server`).
> **Bổ sung cho:** `quy-trinh-chuyen-phong.md` (mục 4.2, 7.2) và `STUDENT_FLOWS_FE_INTEGRATION.md` (mục 6.4, 6.5, 6.7b).
> **Trạng thái:** FE đã hiện thực xong và đang gửi các field mới bên dưới. BE hiện bỏ qua các field này nên chưa có hiệu lực — cần BE cập nhật để chặn thật.

## 1. Bối cảnh & quy tắc mới

Khi phòng mới **rẻ hơn** phòng cũ, hệ thống tính `refundAmount` (số tiền KTX phải hoàn trả sinh viên). Trước đây BQL có thể phê duyệt mà chỉ tick "đã hoàn trả" (hoặc không tick, để `awaiting_settlement`), **không có bằng chứng** việc hoàn tiền đã diễn ra.

**Quy tắc mới:** với yêu cầu có `refundAmount > 0`, BQL **chỉ phê duyệt được khi đã đính kèm ≥ 1 chứng từ đã hoàn trả** (ảnh chuyển khoản / biên lai / phiếu chi). Việc phê duyệt đồng thời là việc xác nhận đã hoàn trả — không còn nhánh "duyệt trước, hoàn trả sau" cho luồng thường.

Phạm vi: **chỉ** khoản hoàn trả (phòng mới rẻ hơn). Trường hợp phòng mới đắt hơn (sinh viên nộp thêm qua `Bill`) và cùng giá **không đổi**.

## 2. Hành vi FE (để BE hiểu đầu vào)

Ở trang quản trị, khi BQL bấm **Phê duyệt** một yêu cầu `pending`:

- Nếu `GET /management/room-transfer-requests/{id}/price-preview` trả `refundAmount > 0` → hiện modal **"Xác nhận hoàn trả trước khi phê duyệt"**: số tiền phải hoàn, tải chứng từ (ảnh PNG/JPG hoặc PDF, tối đa 5 tệp, upload trước qua `POST /attachments`), ghi chú tuỳ chọn, tick "Tôi xác nhận đã hoàn trả đủ …". Nút Phê duyệt chỉ bật khi có ≥ 1 chứng từ **và** đã tick. Bấm xong mới gọi `PUT .../approve`.
- Ngược lại → gọi `PUT .../approve` ngay như cũ.

FE dùng preview nên **không phải nguồn sự thật**: preview có thể lệch số cuối cùng lúc duyệt (qua mốc tháng — xem `quy-trinh-chuyen-phong.md` mục 5) hoặc gọi preview thất bại. **BE phải tự kiểm tra** theo mục 4, không tin FE.

Nút **"Đã hoàn trả tiền thừa"** (`PUT .../mark-refunded`, dành cho yêu cầu cũ đang `awaiting_settlement` còn nợ hoàn trả) cũng dùng chính modal này → cũng bắt buộc chứng từ.

## 3. Thay đổi API

### 3.1 `PUT /management/room-transfer-requests/{id}/approve`

Body — thêm 2 field (giữ nguyên các field cũ):

```json
{
  "note": "Đồng ý cho chuyển phòng",
  "assetEvaluations": [],
  "refunded": true,
  "refundProofAttachmentIds": ["3d2b1a0c-...", "9f8e7d6c-..."],
  "refundNote": "Chuyển khoản VCB, mã GD FT26091200123"
}
```

| Field | Kiểu | Ghi chú |
|---|---|---|
| `refunded` | boolean | FE gửi `true` khi có chứng từ, `false` khi không có khoản hoàn trả |
| `refundProofAttachmentIds` | string[] | ID từ `POST /attachments`. FE luôn gửi mảng (rỗng nếu không có hoàn trả) |
| `refundNote` | string \| null | Tuỳ chọn, ≤ 300 ký tự. Mã giao dịch / hình thức hoàn trả |

### 3.2 `PUT /management/room-transfer-requests/{id}/mark-refunded`

```json
{
  "note": "Chuyển khoản ngày 12/09",
  "proofAttachmentIds": ["3d2b1a0c-..."]
}
```

`proofAttachmentIds` **bắt buộc**, ≥ 1 phần tử (xem 4.2).

### 3.3 Response `RoomTransferRequestResponse` (mọi `GET`/`approve`/`mark-refunded`/…)

Thêm field (không breaking):

```json
{
  "refundAmount": 600000,
  "refundConfirmed": true,
  "refundConfirmedBy": "admin01",
  "refundConfirmedAt": "2026-09-12T02:00:00Z",
  "refundProofs": [
    { "id": "3d2b1a0c-...", "name": "ck-vcb.jpg", "size": "245.3 KB", "kind": "image", "url": "https://res.cloudinary.com/..." }
  ]
}
```

- `refundProofs`: `AttachmentSummary[]` (cùng cấu trúc `attachments` hiện có), luôn là mảng — `[]` khi chưa có. Dùng `attachmentService.resolveSummaries(...)`.
- FE cần `refundProofs` để hiện lại chứng từ trong chi tiết yêu cầu (cả trang BQL lẫn trang "Yêu cầu của tôi" của sinh viên).

## 4. Logic BE

### 4.1 `RoomTransferRequestService.approve(...)`

Trong nhánh `priceDifference.signum() < 0` (đã tính `refundAmount`):

```java
BigDecimal refundAmount = priceDifference.negate();
request.setRefundAmount(refundAmount);

List<String> proofIds = processRequest != null ? processRequest.refundProofAttachmentIds() : null;
boolean refunded = processRequest != null && Boolean.TRUE.equals(processRequest.refunded());
if (!refunded || proofIds == null || proofIds.isEmpty()) {
    throw new ApiException(HttpStatus.BAD_REQUEST,
        "Yêu cầu có khoản hoàn trả " + refundAmount + "đ — cần đính kèm chứng từ đã hoàn trả để phê duyệt");
}
validateRefundProofs(proofIds);                       // 4.3
request.getRefundProofAttachmentIds().addAll(proofIds);
request.setRefundConfirmed(true);
request.setRefundConfirmedBy(staffUsername);
request.setRefundConfirmedAt(now);
appendRefundNote(request, processRequest.refundNote()); // nối vào processedNote, xem 4.4
// refundPending KHÔNG còn nhánh true trong luồng approve
```

Hệ quả: `refundPending` luôn `false` sau `approve` → nếu không có hoá đơn tất toán (`hasSettlement = false`) thì hoàn tất chuyển phòng ngay trong response `approve` (đổi giường, tạo hồ sơ lưu trú, tạo biên bản nhận phòng mới) — đúng hành vi FE mong đợi.

Các điểm cần giữ:

- **Kiểm tra phải chạy TRƯỚC mọi ghi DB** (trước `inspectAssets`, trước `billService.createFromRoomTransferSettlement`) — hoặc dựa vào `@Transactional` rollback khi ném lỗi. Nếu để lỗi ném sau khi đã tạo `Bill`/lưu `RoomTransferAssetEvaluation` mà transaction không rollback thì để lại dữ liệu rác. Khuyến nghị: tính `priceDifference` và kiểm tra chứng từ ngay sau khi kiểm tra trạng thái yêu cầu.
- Phòng mới **không rẻ hơn** (`priceDifference >= 0`): **bỏ qua** `refunded`/`refundProofAttachmentIds`/`refundNote` (không lưu, không lỗi). FE có thể gửi rỗng.
- Không được lưu chứng từ khi không có khoản hoàn trả.

> **Lỗi race đã biết:** FE chỉ hiện modal khi preview báo có hoàn trả. Nếu số cuối cùng lúc duyệt khác preview (qua mốc tháng: preview không hoàn trả nhưng lúc duyệt lại có), BE trả `400` ở trên. FE hiện thông báo lỗi; BQL tải lại trang, preview mới sẽ có hoàn trả và modal xuất hiện. Không cần xử lý thêm ở BE. Nếu muốn FE nhận biết chắc chắn, có thể thêm mã lỗi máy đọc được (vd `errorCode = "REFUND_PROOF_REQUIRED"`) vào body lỗi — tuỳ chọn.

### 4.2 `RoomTransferRequestService.markRefunded(...)`

Giữ các kiểm tra hiện có (đang `awaiting_settlement`, có `refundAmount`, chưa `refundConfirmed`). Thêm:

```java
List<String> proofIds = processRequest != null ? processRequest.proofAttachmentIds() : null;
if (proofIds == null || proofIds.isEmpty()) {
    throw new ApiException(HttpStatus.BAD_REQUEST, "Cần đính kèm chứng từ đã hoàn trả");
}
validateRefundProofs(proofIds);
request.getRefundProofAttachmentIds().addAll(proofIds);
```

Phần còn lại giữ nguyên (`refundConfirmed*`, nối `note` vào `processedNote`, `syncSettlement` để hoàn tất nếu đây là điều kiện cuối cùng).

DTO: `RoomTransferProcessRequest` đang dùng chung cho `reject` và `mark-refunded`. **Không** thêm `proofAttachmentIds` vào DTO dùng chung (sẽ lọt vào `reject`) — tạo `RoomTransferMarkRefundedRequest(String note, List<String> proofAttachmentIds)` riêng. Tương tự thêm `refundProofAttachmentIds`, `refundNote` vào `RoomTransferApproveRequest`.

### 4.3 `validateRefundProofs(List<String> ids)`

- Tối đa **5** phần tử, không trùng (`400` nếu vượt/trùng).
- `attachmentService.validateExists(ids)` (đã có, dùng như `attachmentIds` của yêu cầu).
- Không kiểm tra loại tệp ở đây: `POST /attachments` hiện nhận mọi loại tệp ≤ 10MB; FE chỉ giới hạn `accept` PNG/JPG/PDF. Nếu muốn chặn cứng loại tệp thì làm ở `AttachmentService` (ngoài phạm vi này).

### 4.4 `refundNote`

Không thêm cột mới. Nối vào `processedNote` theo đúng quy ước sẵn có của `mark-refunded` (`"<note duyệt> | Hoàn trả: <refundNote>"`, hoặc chỉ `"Hoàn trả: <refundNote>"` nếu `note` duyệt rỗng). Bỏ qua nếu `refundNote` rỗng/blank.

## 5. Thay đổi dữ liệu

`RoomTransferRequest` — thêm:

```java
@ElementCollection
@CollectionTable(
        name = "room_transfer_request_refund_proofs",
        joinColumns = @JoinColumn(name = "request_id"))
@Column(name = "attachment_id", length = 36)
private List<String> refundProofAttachmentIds = new ArrayList<>();
```

Migration — `src/main/resources/database/room_transfer_refund_proof_schema.sql` (prod chạy `ddl-auto=validate` nên **chạy trước khi deploy**, cùng lý do `room_transfer_settlement_schema.sql`):

```sql
CREATE TABLE IF NOT EXISTS room_transfer_request_refund_proofs (
    request_id VARCHAR(40) NOT NULL,
    attachment_id VARCHAR(36),
    CONSTRAINT fk_room_transfer_refund_proofs_request
        FOREIGN KEY (request_id) REFERENCES room_transfer_requests (id)
);

CREATE INDEX IF NOT EXISTS idx_room_transfer_refund_proofs_request
    ON room_transfer_request_refund_proofs (request_id);
```

Không có FK tới bảng attachments (cùng quy ước `room_transfer_request_attachments`, `room_transfer_asset_evaluation_evidence`). Không có CHECK constraint mới nào cần nới.

`RoomTransferRequestResponse.from(...)` nhận thêm `List<AttachmentSummaryResponse> refundProofs`; `toResponse` gọi `attachmentService.resolveSummaries(request.getRefundProofAttachmentIds())`.

## 6. Dữ liệu cũ & tương thích

- Yêu cầu đã `refundConfirmed = true` **trước** thay đổi này: `refundProofs = []`, **không backfill**, không chặn gì. FE hiện khối chứng từ chỉ khi mảng có phần tử.
- Yêu cầu cũ đang `awaiting_settlement` còn nợ hoàn trả: phải qua `mark-refunded` **kèm chứng từ** (mục 4.2).
- Chứng từ **bất biến** sau khi lưu (không có API sửa/xoá).
- Khi `force-complete` (nút này đã được ẩn ở FE nhưng API còn): giữ nguyên, **không** yêu cầu chứng từ; khoản `refundAmount` chưa xác nhận vẫn để nguyên như `quy-trinh-chuyen-phong.md` mục 9.

## 7. Ma trận hành vi `approve`

| Kết quả tính chênh lệch | Body | Kết quả |
|---|---|---|
| Phòng mới **rẻ hơn** | `refunded=true` + ≥ 1 chứng từ hợp lệ | Lưu chứng từ, `refundConfirmed=true`; không còn hoá đơn → hoàn tất ngay (`approved`) |
| Phòng mới **rẻ hơn** | thiếu chứng từ hoặc `refunded=false` | `400`, **không** ghi gì (rollback) |
| Phòng mới **rẻ hơn** | chứng từ không tồn tại / >5 / trùng | `400` |
| Phòng mới **đắt hơn** | bất kỳ (FE gửi rỗng) | Như hiện tại: sinh `Bill`, `awaiting_settlement`; bỏ qua field hoàn trả |
| **Cùng giá** / thiếu dữ liệu tính | bất kỳ | Như hiện tại; bỏ qua field hoàn trả |

## 8. Checklist test

- [ ] Phòng rẻ hơn, `approve` đủ chứng từ → `200`, `status=approved`, `refundConfirmed=true`, `refundConfirmedBy/At` đúng, `refundProofs` đủ tệp, có biên bản nhận phòng mới.
- [ ] Phòng rẻ hơn, `approve` không chứng từ → `400`; yêu cầu vẫn `pending`; **không** có `Bill`, không có `RoomTransferAssetEvaluation`, giường đích vẫn `AVAILABLE`.
- [ ] Phòng rẻ hơn, `refunded=true` nhưng mảng rỗng → `400`.
- [ ] Chứng từ ID không tồn tại → `400`; 6 tệp → `400`; trùng ID → `400`.
- [ ] `refundNote` được nối vào `processedNote` đúng dạng, không ghi đè note duyệt.
- [ ] Phòng đắt hơn, gửi kèm chứng từ → chứng từ **không** được lưu; luồng `awaiting_settlement` như cũ.
- [ ] Cùng giá → như cũ, không lỗi khi FE gửi mảng rỗng.
- [ ] Phòng rẻ hơn **và** có hoá đơn (`compensation`) → chứng từ vẫn bắt buộc; sau `approve` vào `awaiting_settlement` với `refundConfirmed=true`, chỉ còn chờ hoá đơn.
- [ ] `mark-refunded` không chứng từ → `400`; có chứng từ → `refundConfirmed=true`, hoàn tất nếu không còn hoá đơn.
- [ ] `reject` **không** bị ảnh hưởng bởi DTO mới.
- [ ] `GET` chi tiết (sinh viên chủ yêu cầu và nhân viên) trả `refundProofs`; sinh viên khác → `404` như cũ.
- [ ] Yêu cầu cũ (đã `refundConfirmed`, không chứng từ) → `refundProofs: []`, không lỗi.
- [ ] Chạy migration lên DB prod-like với `ddl-auto=validate` → app khởi động được.

## 9. Thứ tự hiện thực đề xuất

1. Migration + `refundProofAttachmentIds` trên entity + field `refundProofs` ở response (không đổi hành vi, deploy được độc lập).
2. DTO mới/mở rộng: `RoomTransferApproveRequest`, `RoomTransferMarkRefundedRequest`.
3. Kiểm tra chứng từ ở `approve` và `markRefunded` (mục 4) + `validateRefundProofs`.
4. Test theo mục 8.

> Bước 1 phải lên trước bước 3 khi deploy: FE đã gửi field mới từ trước, và FE chỉ **hiển thị** chứng từ khi BE trả `refundProofs`. Nếu bật kiểm tra (bước 3) mà FE chưa build lại bản mới, BQL sẽ không duyệt được yêu cầu hoàn trả — nên deploy FE trước hoặc cùng lúc.
