# Luồng trả phòng mới — yêu cầu cho Backend

FE đã làm xong UI cho luồng này. Tài liệu này mô tả những gì BE cần làm để khớp. Các phần "đã có" vẫn giữ nguyên logic cũ (cấn trừ nợ, thả giường, `dormFinancialStatus`, xem `FE_DORM_SETTLEMENT.md`).

## 1. Luồng nghiệp vụ

1. **Sinh viên gửi yêu cầu**: chọn `expectedCheckoutDate` (ngày dự kiến trả phòng) và `preferredInspectionDate` (ngày BQL có thể lên kiểm tra phòng).
2. **Admin tiếp nhận**: xem ngày đề xuất, giữ nguyên hoặc đổi `inspectionDate`, bấm **Tiếp nhận**. BE gửi ngày kiểm tra về cho sinh viên.
3. **Admin kiểm tra phòng**: mở modal kiểm tra tài sản (tình trạng từng tài sản, ảnh minh chứng, các khoản phí phát sinh). BE tính lại cấn trừ nợ như cũ.
4. Sau bước 3 có hai nhánh:
   - **Sinh viên còn phải thanh toán** (nợ + đền bù + phí phát sinh > tiền KTX hoàn): tạo hoá đơn, gửi cho sinh viên, trạng thái `awaiting_settlement`. **Admin không được duyệt** cho đến khi sinh viên trả hết. Đến hạn `expectedCheckoutDate` hệ thống vẫn **thả giường** và ghi `dormFinancialStatus = "unsettled"`.
   - **Sinh viên không phải trả gì** (kể cả KTX hoàn tiền hoặc không có phí): trạng thái `inspected`. Admin mở **modal hoàn tiền** (đủ thông tin sinh viên, tài khoản ngân hàng), hoàn tiền (nếu có) và duyệt → `approved`.
5. Mọi hành động đều **ghi log (audit_logs)** và **gửi thông báo** cho sinh viên và admin (mục 6, 7).

## 2. Trạng thái (`RoomCheckoutRequest.status`)

```
pending ──accept──▶ inspection_scheduled ──inspection──▶ inspected ──approve──▶ approved
   │                                              │
   └─reject─▶ rejected                            └─(sinh viên còn phải trả)──▶ awaiting_settlement
                                                                      │ trả hết nợ (tự động)
                                                                      └──────────▶ inspected
```

| Status | Ý nghĩa |
|---|---|
| `pending` | Sinh viên mới gửi, chờ BQL tiếp nhận. Có thể `reject`. |
| `inspection_scheduled` | BQL đã tiếp nhận và chốt `inspectionDate`. |
| `inspected` | Đã kiểm tra tài sản, sinh viên không còn khoản phải nộp. Chờ hoàn tiền & duyệt. |
| `awaiting_settlement` | Đã kiểm tra, sinh viên còn phải thanh toán. Chặn duyệt. |
| `approved` | Hoàn tất. Giường được thả khi hết `expectedCheckoutDate` (logic `vacatedAt` cũ). |
| `rejected` | Bị từ chối (chỉ từ `pending`). |

`history[].status` (timeline thô) cần có thêm các giá trị `inspection_scheduled` và `inspected`. FE đã có nhãn i18n cho hai giá trị này.
Giá trị cũ `awaiting_approval` không còn cần.

**Migration**: mở rộng ràng buộc `status`. Các yêu cầu `pending` cũ giữ nguyên. Các yêu cầu `awaiting_settlement` / `approved` cũ giữ nguyên, để trống `inspectionDate`.

## 3. Thay đổi API

### 3.1 Tạo yêu cầu — `POST /student/room-checkout-requests`

Thêm trường bắt buộc:

```json
{ "expectedCheckoutDate": "2026-11-30", "preferredInspectionDate": "2026-11-20", "reason": "...", "attachmentIds": [] }
```

Validate: `today <= preferredInspectionDate < expectedCheckoutDate`. Sai trả 400. Gợi ý `code = "INSPECTION_DATE_INVALID"`.

### 3.2 Tiếp nhận — `PUT /management/room-checkout-requests/{id}/accept` (MỚI)

```json
{ "inspectionDate": "2026-11-18", "note": "tuỳ chọn" }
```

- Chỉ khi `status = pending`, còn lại trả 409.
- Validate: `today <= inspectionDate < expectedCheckoutDate`. Sai trả 400 (`INSPECTION_DATE_INVALID`).
- Lưu `inspectionDate`, `inspectionScheduledBy`, chuyển `inspection_scheduled`.
- Trả về `RoomCheckoutRequestResponse`.
- Permission: dùng `ROOM_CHECKOUT_PROCESS`.

### 3.3 Kiểm tra tài sản — `PUT /management/room-checkout-requests/{id}/inspection` (MỚI)

```json
{
  "note": "...",
  "assetEvaluations": [
    { "assetId": "...", "status": "issue", "issueType": "damaged", "note": "...",
      "evidenceAttachmentIds": ["..."], "costAmount": 200000, "costResponsibility": "student" }
  ],
  "extraCharges": [ { "title": "Vệ sinh phòng", "relatedAsset": null, "amount": 100000, "note": null } ]
}
```

- Chỉ khi `status = inspection_scheduled`. FE không chặn ngày hiện tại so với `inspectionDate`; BE tuỳ chọn có chặn kiểm tra sớm hơn ngày hẹn hay không.
- Đây là phần tách ra từ `approve` cũ. Logic giữ nguyên:
  - Lưu `assetEvaluations`, `extraCharges`, `compensationAmount`, `assetInspectionCompletedAt`.
  - Tính `rentRefundAmount`, **cấn trừ vào nợ** (`debtOffsetAmount`), `refundPayoutAmount` như hiện tại.
  - Nếu sau cấn trừ sinh viên vẫn còn nợ: tạo bill phát sinh (đền bù, phí), chuyển `awaiting_settlement`.
  - Ngược lại: chuyển `inspected`.
- Chưa đặt `refundConfirmed`. Việc hoàn tiền thực tế nằm ở `approve`.
- Trả về `RoomCheckoutRequestResponse` (FE dựa vào `status` trả về để báo kết quả).

`GET .../{id}/asset-checklist` và `GET .../{id}/refund-preview` giờ phải gọi được khi `status = inspection_scheduled`. Trước đây chỉ `pending`. Với status khác trả 409 như cũ.

### 3.4 Duyệt + hoàn tiền — `PUT /management/room-checkout-requests/{id}/approve` (ĐỔI)

Body rút gọn (bỏ `assetEvaluations`, `extraCharges`):

```json
{ "note": "...", "refunded": true, "refundProofAttachmentIds": ["..."], "refundNote": "..." }
```

- Chỉ khi `status = inspected`.
  - Nếu `awaiting_settlement`: trả **409** với `code = "SETTLEMENT_NOT_COMPLETED"` ("Sinh viên chưa thanh toán xong, chưa thể duyệt").
  - Các status khác: 409.
- Nếu `refundPayoutAmount > 0`: bắt buộc `refunded = true` và ≥ 1 chứng từ (logic hiện có). Nếu `refundPayoutAmount = 0`: bỏ qua chứng từ.
- Đặt `refundConfirmed`, `refundConfirmedBy`, `refundConfirmedAt`, chuyển `approved`.

### 3.5 Tự động khi sinh viên thanh toán

Trong `POST /student/bills/{id}/payment`, khi bill thuộc yêu cầu `awaiting_settlement` và **mọi bill của yêu cầu đã trả**:
- Chuyển yêu cầu về `inspected`.
- Gửi thông báo cho admin ("Sinh viên đã thanh toán, có thể hoàn tiền & duyệt").
- Cập nhật `dormFinancialStatus` về `cleared` nếu hết nợ (logic có sẵn).

### 3.6 Scheduler thả giường

Giữ như cũ nhưng áp dụng cho **cả `awaiting_settlement` và `inspected` lẫn `approved`**: khi qua hết `expectedCheckoutDate`, thả giường (`vacatedAt`), đăng ký KTX → `COMPLETED`.

- Nếu còn nợ: `students.dorm_financial_status = 'unsettled'`.
- Yêu cầu vẫn giữ nguyên status (`awaiting_settlement` vẫn chờ thanh toán, vẫn chặn duyệt).
- Admin vẫn có `force-complete` như cũ.
- Yêu cầu `pending` / `inspection_scheduled` quá hạn `expectedCheckoutDate` mà chưa xử lý: BE tự quyết, đề xuất để sinh viên không bị kẹt. Gợi ý chuyển thành `expired` và báo cho cả hai bên.

### 3.7 Response `RoomCheckoutRequestResponse` — trường mới

| Trường | Kiểu | Ghi chú |
|---|---|---|
| `preferredInspectionDate` | `yyyy-MM-dd` \| null | Ngày sinh viên đề xuất |
| `inspectionDate` | `yyyy-MM-dd` \| null | Ngày BQL chốt |
| `inspectionScheduledBy` | string \| null | Tên người tiếp nhận |
| `inspectionCompletedBy` | string \| null | Tên người kiểm tra tài sản |

`refundRecipient` đã có (đủ thông tin sinh viên + tài khoản). Cần trả cho mọi status từ `inspected` trở đi, vì modal hoàn tiền dùng nó.
Thêm `status` mới vào filter `GET /management/room-checkout-requests?status=` (FE gọi đếm theo từng status).
`settlementMessage` / `settlementActionPath`: giữ nguyên như `FE_DORM_SETTLEMENT.md`. Chỉ cần trả khi `awaiting_settlement`.

## 4. Quy tắc tiền (giữ nguyên)

```
tiền hoàn thuê = giá phòng × số tháng còn lại            (rentRefundAmount)
khoản sinh viên nợ = nợ hiện tại + đền bù tài sản + phí phát sinh
cấn trừ         = min(tiền hoàn, khoản sinh viên nợ)      (debtOffsetAmount)
KTX chi trả     = max(0, tiền hoàn − khoản sinh viên nợ)   (refundPayoutAmount)
sinh viên còn nợ = max(0, khoản sinh viên nợ − tiền hoàn)
```

Sinh viên còn nợ > 0 → `awaiting_settlement`, ngược lại → `inspected`.

## 5. Thông tin sinh viên (admin) và hồ sơ cá nhân (student)

FE đã hiển thị **toàn bộ** trường BE trả về, và **số tài khoản hiện đầy đủ, không che**.

- `POST /management/students/searchRequest` (item của danh sách): FE đọc thêm các trường sau. BE cần trả chúng nếu hiện chưa trả (đã có ở `GET /student/profile`). Trường nào null thì FE hiện "—".
  `className, placeOfBirth, nationality, ethnicity, religion, studentType, policyCategory, region, documentType, documentIssueDate, documentIssuedBy, documentExpiryDate, contactAddress, university, campus, major, specialization, educationSystem, educationLevel, enrollmentDate, coursePeriod, currentAcademicYear, accountHolder, accountNumber, bankName, bankBranch, emergencyContacts[]`
  Mỗi `emergencyContacts[]` có `{ id, fullName, relationship, phone, address }`.
- `dormFinancialStatus` (`cleared` | `unsettled`): trả cả ở `GET /student/profile` và item trong danh sách sinh viên.
- Nếu muốn giữ danh sách nhẹ, có thể thêm `GET /management/students/{id}` trả full và FE sẽ gọi khi mở modal. Báo FE nếu chọn cách này.
- Quyền: số tài khoản hiển thị đầy đủ cho người có quyền xem sinh viên. BE tự cân nhắc phân quyền (đây là dữ liệu nhạy cảm).

## 6. Audit log (`audit_logs`)

Ghi **mọi hành động**, mỗi dòng gồm người thực hiện (tên, username, vai trò), `occurredAt`, `requestId`, studentCode, và dữ liệu thay đổi. Category: `ROOM_CHECKOUT`. Riêng hoàn tiền dùng category `REFUND` như hiện tại.

| Action | Khi nào | Dữ liệu cần lưu |
|---|---|---|
| `TAO_YEU_CAU_TRA_PHONG` | Sinh viên gửi | `expectedCheckoutDate`, `preferredInspectionDate`, lý do |
| `TIEP_NHAN_YEU_CAU_TRA_PHONG` | Admin accept | `inspectionDate`, ngày đề xuất, ghi chú. Ghi rõ nếu admin đổi ngày so với đề xuất |
| `TU_CHOI_YEU_CAU_TRA_PHONG` | Admin reject | lý do |
| `KIEM_TRA_TAI_SAN_TRA_PHONG` | Admin inspection | từng tài sản + tình trạng + số ảnh minh chứng, tổng đền bù, tổng phí phát sinh, số tiền cấn trừ, kết quả (`awaiting_settlement` / `inspected`) |
| `TAO_HOA_DON_TRA_PHONG` | Sinh viên còn phải trả | danh sách bill, tổng tiền |
| `THANH_TOAN_HOA_DON_TRA_PHONG` | Sinh viên trả bill thuộc yêu cầu | bill, số tiền, còn nợ hay không |
| `HOAN_TIEN_TRA_PHONG` | Admin approve, có chi trả | như hiện tại (số tiền, chứng từ, tài khoản nhận) |
| `DUYET_YEU_CAU_TRA_PHONG` | Admin approve | ghi cả khi không có tiền hoàn |
| `THA_GIUONG_TRA_PHONG` | Scheduler | `vacatedAt`, `dormFinancialStatus` sau khi thả |
| `DANH_DAU_CHUA_HOAN_TAT_CONG_NO` | Scheduler đặt `unsettled` | số nợ còn lại |
| `HOAN_TAT_NGOAI_QUY_TRINH` | force-complete | lý do |
| `HET_HAN_YEU_CAU_TRA_PHONG` | Nếu BE làm mục 3.6 | |

Chặn duyệt khi chưa thanh toán (409 `SETTLEMENT_NOT_COMPLETED`) cũng nên ghi log mức cảnh báo nếu hệ thống đang log các lần bị chặn.

## 7. Thông báo (notification)

`path` là đường dẫn FE điều hướng khi bấm. Đường dẫn sinh viên: `/student/requests?kind=roomCheckout&id={id}`. Đường dẫn admin: `/requests/room-checkouts?id={id}`.

| Sự kiện | Người nhận | Tiêu đề gợi ý | Loại | Path |
|---|---|---|---|---|
| Sinh viên gửi yêu cầu | Admin/nhân viên | Yêu cầu trả phòng mới (kèm ngày dự kiến + ngày đề xuất kiểm tra) | INFO | admin |
| Admin tiếp nhận | Sinh viên | BQL đã hẹn ngày kiểm tra phòng (kèm `inspectionDate`) | INFO | student |
| Admin từ chối | Sinh viên | Yêu cầu trả phòng bị từ chối | WARNING | student |
| Kiểm tra xong, sinh viên còn phải trả | Sinh viên | Cần thanh toán khoản phát sinh (kèm số tiền) | WARNING | `/student/debts` |
| Kiểm tra xong, sinh viên còn phải trả | Admin | Đã gửi khoản thanh toán cho sinh viên | INFO | admin |
| Kiểm tra xong, sinh viên không phải trả | Sinh viên | Đã kiểm tra phòng xong, chờ hoàn tiền & duyệt | INFO | student |
| Kiểm tra xong, sinh viên không phải trả | Admin | Yêu cầu sẵn sàng hoàn tiền & duyệt | INFO | admin |
| Sinh viên trả hết nợ của yêu cầu | Admin | Sinh viên đã thanh toán, có thể duyệt | SUCCESS | admin |
| Sinh viên trả hết nợ của yêu cầu | Sinh viên | Đã ghi nhận thanh toán | SUCCESS | student |
| Admin duyệt (có hoàn tiền) | Sinh viên + Admin | Hoàn tiền thành công (đã có) | SUCCESS | student / admin |
| Admin duyệt (không có hoàn tiền) | Sinh viên + Admin | Yêu cầu trả phòng đã được duyệt | SUCCESS | student / admin |
| Thả giường khi còn nợ | Sinh viên + Admin | Chưa hoàn tất công nợ (đã có trong `FE_DORM_SETTLEMENT.md`) | WARNING | `/student/debts` / `/students` |
| Sắp đến ngày kiểm tra (gợi ý, tuỳ chọn) | Sinh viên + Admin | Nhắc kiểm tra phòng vào ngày mai | INFO | |

## 8. Migration

- Ràng buộc `room_checkout_requests.status`: thêm `inspection_scheduled`, `inspected`.
- Thêm cột: `preferred_inspection_date DATE NULL`, `inspection_date DATE NULL`, `inspection_scheduled_by`, `inspection_scheduled_at`, `inspection_completed_by`.
- Dữ liệu cũ: `preferred_inspection_date` để NULL (FE hiện "—"). Không backfill. `POST` mới mới bắt buộc trường này.
- Backfill sinh viên đã rời KTX mà còn nợ → `dorm_financial_status = 'unsettled'` nếu chưa có.

## 9. Các điểm cần BE xác nhận lại với FE

1. Quy tắc "nhỏ hơn ngày dự kiến": FE dùng **nghiêm ngặt** (`inspectionDate < expectedCheckoutDate`). Nếu `expectedCheckoutDate` là hôm nay hoặc ngày mai thì sinh viên không chọn được ngày đề xuất hợp lệ. Nếu muốn cho phép kiểm tra trong chính ngày dự kiến, báo FE nới lên `<=`.
2. Cách xử lý yêu cầu `pending` / `inspection_scheduled` quá hạn ngày dự kiến (mục 3.6).
3. Chọn trả đủ thông tin sinh viên trong danh sách hay tách endpoint chi tiết (mục 5).
