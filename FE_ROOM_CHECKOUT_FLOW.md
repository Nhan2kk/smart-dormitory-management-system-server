# Luồng trả phòng mới — BE đã làm, FE rà soát

Tài liệu này mô tả những gì BE **đã triển khai** cho `BE_ROOM_CHECKOUT_FLOW_SPEC.md`. FE đối chiếu với UI đã làm; chỗ nào lệch thì báo lại BE.

> **Việc cần làm trước khi test**: chạy migration `src/main/resources/database/room_checkout_inspection_schema.sql`.

## 1. Trạng thái (`status`, chữ thường)

```
pending ──accept──▶ inspection_scheduled ──inspection──▶ inspected ──approve──▶ approved
   │                       │                                  ▲
   ├─reject─▶ rejected     │                                  │ sinh viên trả hết (tự động)
   │                       └──inspection (còn nợ)──▶ awaiting_settlement
   └─ quá hạn expectedCheckoutDate (pending / inspection_scheduled) ──▶ expired
```

| Status | Ý nghĩa | Admin được làm |
|---|---|---|
| `pending` | Chờ BQL tiếp nhận | accept, reject |
| `inspection_scheduled` | Đã chốt `inspectionDate` | inspection |
| `inspected` | Đã kiểm tra, sinh viên không phải trả | approve (hoàn tiền nếu có) |
| `awaiting_settlement` | Đã kiểm tra, sinh viên còn phải trả | **không duyệt được** (409), force-complete |
| `approved` | Đã duyệt | force-complete nếu chưa `vacatedAt` |
| `rejected` | Bị từ chối (chỉ từ `pending`) | — |
| `expired` | **Mới, ngoài spec**: quá ngày dự kiến mà chưa xử lý | — |

`awaiting_approval` không còn xuất hiện. Yêu cầu cũ giữ nguyên status, `inspectionDate`/`preferredInspectionDate` = `null` (hiện "—").

`history[].status` có thêm: `inspection_scheduled`, `inspected`, `expired`. Các giá trị còn lại: `submitted`, `awaiting_settlement`, `approved`, `vacated`, `rejected`.

Filter `GET /management/room-checkout-requests?status=` nhận thêm `inspection_scheduled`, `inspected`, `expired` (không phân biệt hoa thường).

## 2. API

### 2.1 Sinh viên tạo yêu cầu — `POST /student/room-checkout-requests`
```json
{ "expectedCheckoutDate": "2026-11-30", "preferredInspectionDate": "2026-11-20", "reason": "...", "studentNote": null, "attachmentIds": [] }
```
- `preferredInspectionDate` **bắt buộc**.
- Validate: `hôm nay <= preferredInspectionDate < expectedCheckoutDate` (nghiêm ngặt). Sai → **400** `code = "INSPECTION_DATE_INVALID"`.
- Nếu `expectedCheckoutDate` là hôm nay/ngày mai thì sinh viên không chọn được ngày hợp lệ → FE nên chặn/giải thích ở UI.

### 2.2 Tiếp nhận — `PUT /management/room-checkout-requests/{id}/accept` (MỚI)
```json
{ "inspectionDate": "2026-11-18", "note": "tuỳ chọn, tối đa 500 ký tự" }
```
- Chỉ khi `pending`, khác → **409**.
- Cùng quy tắc ngày như trên → 400 `INSPECTION_DATE_INVALID`.
- Trả `RoomCheckoutRequestResponse` với `status = inspection_scheduled`.
- Quyền: `tra_phong.xu_ly`.

### 2.3 Kiểm tra tài sản — `PUT /management/room-checkout-requests/{id}/inspection` (MỚI)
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
- Chỉ khi `inspection_scheduled`, khác → 409. **Không** chặn kiểm tra sớm hơn `inspectionDate`.
- Tài sản không nêu trong `assetEvaluations` mặc định `ok`.
- Kết quả dựa vào `status` trả về:
  - `awaiting_settlement`: sinh viên còn phải trả → BE đã tạo hoá đơn, gửi thông báo.
  - `inspected`: không phải trả → mở modal hoàn tiền.
- Chưa hoàn tiền ở bước này (`refundConfirmed` vẫn `false`).

### 2.4 Duyệt + hoàn tiền — `PUT /management/room-checkout-requests/{id}/approve` (ĐỔI)
Body rút gọn, **đã bỏ `assetEvaluations`, `extraCharges`**:
```json
{ "note": "...", "refunded": true, "refundProofAttachmentIds": ["..."], "refundNote": "..." }
```
- Chỉ khi `inspected`.
- `awaiting_settlement` → **409**, `code = "SETTLEMENT_NOT_COMPLETED"`, message "Sinh viên chưa thanh toán xong, chưa thể duyệt".
- Các status khác → 409 (không có `code`).
- Nếu `refundPayoutAmount > 0`: bắt buộc `refunded = true` + ≥ 1 chứng từ, thiếu → 400. Nếu `= 0`: bỏ qua các trường hoàn tiền.
- Kết quả: `status = approved`, `refundConfirmed = true` (khi có hoàn).

### 2.5 Không đổi
- `PUT .../{id}/reject` (chỉ từ `pending`), `PUT .../{id}/force-complete`.
- `POST /student/bills/{id}/payment`: khi sinh viên trả hết nợ, yêu cầu `awaiting_settlement` **tự chuyển `inspected`** → FE refetch yêu cầu sau khi thanh toán.

### 2.6 GET kèm điều kiện
- `GET .../{id}/asset-checklist`: dùng được khi đã tiếp nhận (không chặn theo status).
- `GET .../{id}/refund-preview`: **chỉ** khi `inspection_scheduled`, khác → 409.
- `getById` / danh sách có thể tự cập nhật trạng thái (đến hạn thả giường, hết hạn) ngay lúc gọi → status có thể đổi giữa 2 lần tải.

## 3. Response `RoomCheckoutRequestResponse` — trường mới
| Trường | Kiểu |
|---|---|
| `preferredInspectionDate` | `yyyy-MM-dd` \| null |
| `inspectionDate` | `yyyy-MM-dd` \| null |
| `inspectionScheduledBy` | string \| null (username) |
| `inspectionCompletedBy` | string \| null (username) |

- `refundRecipient` trả ở mọi status.
- `settlementMessage` / `settlementActionPath` chỉ có khi `awaiting_settlement` còn nợ.
- Lưu ý: `inspectionScheduledBy`/`inspectionCompletedBy` là **username**, không phải tên hiển thị.

## 4. Quy tắc tiền (không đổi)
```
cấn trừ          = min(tiền hoàn thuê, nợ + đền bù + phí phát sinh)   → debtOffsetAmount
KTX chi trả      = max(0, tiền hoàn − khoản sinh viên nợ)            → refundPayoutAmount
sinh viên còn nợ = max(0, khoản sinh viên nợ − tiền hoàn)
còn nợ > 0 → awaiting_settlement, ngược lại → inspected
```

## 5. Thả giường & công nợ
- Qua hết `expectedCheckoutDate`, hệ thống thả giường (`vacatedAt`) cho `inspected`, `awaiting_settlement`, `approved`. Status **giữ nguyên**.
- Còn nợ khi thả → `students.dormFinancialStatus = "unsettled"`.
- `pending` / `inspection_scheduled` quá hạn → `expired` (không thả giường, sinh viên có thể tạo yêu cầu mới).
- Scheduler chạy mỗi giờ (phút 5), nên có độ trễ tối đa ~1 giờ; ngoài ra mỗi lần GET cũng đồng bộ.

## 6. Sinh viên (mục 5 của spec)
- `POST /management/students/searchRequest`: đã trả đủ các trường hồ sơ + `dormFinancialStatus`; **đã bổ sung `emergencyContacts[]`** (trước đây rỗng ở danh sách).
- `GET /management/students/{id}` có sẵn và trả đầy đủ (không cần endpoint mới).
- `accountNumber` trả đầy đủ, không che.

## 7. Thông báo (path FE điều hướng)
Student: `/student/requests?kind=roomCheckout&id={id}`; còn nợ: `/student/debts`. Admin: `/requests/room-checkouts?id={id}`.

| Sự kiện | Người nhận | Loại |
|---|---|---|
| Sinh viên gửi yêu cầu (kèm ngày dự kiến + ngày đề xuất) | Admin/nhân viên | INFO |
| Tiếp nhận (kèm `inspectionDate`) | Sinh viên | INFO |
| Từ chối | Sinh viên | WARNING |
| Kiểm tra xong, còn phải trả (kèm số tiền) | Sinh viên (`/student/debts`) / Admin | WARNING / INFO |
| Kiểm tra xong, không phải trả | Sinh viên / Admin | INFO |
| Sinh viên trả hết | Sinh viên / Admin | SUCCESS |
| Duyệt có hoàn tiền | Sinh viên + Admin ("Hoàn tiền thành công") | SUCCESS |
| Duyệt không hoàn tiền | Sinh viên + Admin | SUCCESS |
| Thả giường / còn nợ | Sinh viên (+ Admin nếu còn nợ) | SUCCESS / WARNING |
| Hết hạn | Sinh viên + Admin | WARNING |

Chưa làm: thông báo nhắc trước ngày kiểm tra (tuỳ chọn trong spec).

## 7b. Audit log (`category = ROOM_CHECKOUT`, riêng hoàn tiền là `REFUND`)
`TAO_YEU_CAU_TRA_PHONG`, `TIEP_NHAN_YEU_CAU_TRA_PHONG` (metadata `changedFromPreferred`), `TU_CHOI_YEU_CAU_TRA_PHONG`, `KIEM_TRA_TAI_SAN_TRA_PHONG`, `TAO_HOA_DON_TRA_PHONG`, `THANH_TOAN_HOA_DON_TRA_PHONG`, `HOAN_TIEN_TRA_PHONG`, `DUYET_YEU_CAU_TRA_PHONG`, `THA_GIUONG_TRA_PHONG`, `DANH_DAU_CHUA_HOAN_TAT_CONG_NO`, `HOAN_TAT_NGOAI_QUY_TRINH`, `HET_HAN_YEU_CAU_TRA_PHONG`. Cần thêm nhãn hiển thị cho các action này ở màn nhật ký nếu có map.

## 8. Điểm cần FE xác nhận
1. Có chấp nhận quy tắc ngày **nghiêm ngặt `<`** `expectedCheckoutDate` không? (nếu muốn `<=` báo BE).
2. Trạng thái **`expired`** là BE tự thêm — FE cần nhãn i18n, màu badge, và thêm vào bộ lọc/đếm theo status.
3. Gọi `approve` kiểu cũ (kèm `assetEvaluations`) sẽ **không còn kiểm tra tài sản** — đảm bảo FE đã chuyển sang `/inspection`.
4. Xử lý 409 `SETTLEMENT_NOT_COMPLETED` (hiển thị message, không coi là lỗi hệ thống) và 400 `INSPECTION_DATE_INVALID`.
