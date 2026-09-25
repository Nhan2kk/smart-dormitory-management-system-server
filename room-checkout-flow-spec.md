# LUỒNG YÊU CẦU TRẢ PHÒNG (CÓ HOÀN TIỀN THUÊ, KIỂM TRA TÀI SẢN, GIỮ GIƯỜNG ĐẾN HẾT NGÀY TRẢ)

> **Đối tượng đọc:** dev backend và frontend (`smart-dormitory-management-system-server`, `smart-dormitory-management-system`).
> **Trạng thái BE:** đã hiện thực (biên dịch được, công thức có test đơn vị `StayPeriodCalculatorTests`; luồng end-to-end chưa được chạy thử).
> **Bổ sung/thay thế:** `STUDENT_FLOWS_FE_INTEGRATION.md` mục 7 (Luồng 4: Yêu cầu trả phòng) và `room-transfer-price-preview-fe-guide.md` (công thức mới).

## 1. Các quy tắc nghiệp vụ đã chốt

| # | Quy tắc |
|---|---|
| R1 | Tiền thuê đã đóng cả kỳ (6 hoặc 12 tháng). Sinh viên trả phòng sớm thì **hoàn lại phần các tháng chưa ở** |
| R2 | Cách tính số tháng đã ở: tháng nguyên + phần lẻ. Phần lẻ **1–15 ngày = 0.5 tháng**, **trên 15 ngày = 1 tháng**, 0 ngày lẻ = 0. **Áp dụng cho cả chuyển phòng** (đã cập nhật) |
| R3 | **Không dùng tiền cọc.** Các field cọc trong response giữ lại để tương thích nhưng luôn `0` |
| R4 | **Giữ giường đến hết ngày trả phòng dự kiến** (`expectedCheckoutDate`). Sau ngày đó hệ thống mới giải phóng giường, đặt sinh viên `INACTIVE` và ghi hồ sơ lưu trú |
| R5 | Chỉ BQL nhập chi phí. **Không có `settlement-preview` cho sinh viên**; BQL có `refund-preview` để biết có cần chứng từ hoàn trả |
| R6 | Sau cấn trừ (R7), nếu KTX **còn phải chi trả tiền cho sinh viên** thì BQL **bắt buộc đính kèm ≥ 1 chứng từ hoàn trả** mới được duyệt (cùng quy tắc chứng từ như chuyển phòng). Cấn trừ hết thì không cần chứng từ |
| R7 | **Cấn trừ tự động giữa tiền hoàn và nợ, CHỈ khi trả phòng** (các yêu cầu khác như chuyển phòng không cấn trừ). Nợ = mọi hoá đơn `pending`/`failed` của sinh viên (đền bù vừa sinh, chi phí sửa chữa cũ, đền bù chuyển phòng...). Xem mục 2b |

## 2. Công thức tiền thuê hoàn lại

```
usedMonths      = số tháng đã ở, tính từ stayStartDate (biên bản nhận phòng ĐĂNG KÝ) đến HẾT ngày expectedCheckoutDate
                  (ngày trả phòng cũng được tính là đã ở, vì giường giữ đến hết ngày đó)
remainingMonths = totalMonths − usedMonths            (có thể lẻ 0.5)
rentRefund      = giá phòng 1 tháng (Room.price của phòng đang ở) × remainingMonths   (làm tròn HALF_UP về đồng)
```

Ví dụ (kỳ 6 tháng, phòng 1.700.000đ/tháng, bắt đầu ở 25/09/2026):

| Ngày trả phòng | Đã ở | Còn lại | Hoàn |
|---|---|---|---|
| 25/09 (trả ngay ngày đầu) | 1 ngày → 0.5 | 5.5 | 9.350.000đ |
| 05/10 | 11 ngày → 0.5 | 5.5 | 9.350.000đ |
| 15/10 | 21 ngày → 1 | 5 | 8.500.000đ |
| 25/12 | 3 tháng + 1 ngày → 3.5 | 2.5 | 4.250.000đ |
| Sau khi hết kỳ | 6 | 0 | 0 (không hoàn) |

- Dùng giá phòng **đang ở** (sau các lần chuyển phòng, phần chênh lệch giá đã được tất toán riêng).
- Không có biên bản đăng ký để tính → không hoàn (số tiền 0, các thành phần `null`).
- Mốc bắt đầu kỳ là biên bản đăng ký gốc (`stayStartDate`), không reset theo các lần chuyển phòng.

## 2b. Cấn trừ tiền hoàn với nợ (chỉ khi trả phòng)

```
tiền hoàn (gộp)   R = rentRefund (mục 2)
nợ                D = hoá đơn cũ còn nợ + đền bù tài sản BQL nhập lúc duyệt + extraCharges
cấn trừ           = min(R, D)
KTX chi trả       = max(0, R − D)      → cần chứng từ khi > 0
sinh viên còn nợ  = max(0, D − R)      → yêu cầu sang awaiting_settlement, sinh viên phải nộp phần còn lại
```

Cách trừ vào từng hoá đơn: **hoá đơn cũ nhất trước**. Hoá đơn được trừ đủ → chuyển `paid`, `paymentMethod = "Cấn trừ tiền hoàn trả phòng"`. Hoá đơn chỉ được trừ một phần → **giảm `amount`** đi phần đã trừ và ghi vào tiêu đề (vd `... (đã cấn trừ 80000đ từ tiền hoàn trả phòng)`), vẫn `pending`.

| Ví dụ (R = 9.350.000đ) | Nợ D | Cấn trừ | KTX chi trả | Sinh viên còn nợ | Kết quả |
|---|---|---|---|---|---|
| Không nợ | 0 | 0 | 9.350.000đ (cần chứng từ) | 0 | `approved` |
| Nợ 250.000đ | 250.000đ | 250.000đ | 9.100.000đ (cần chứng từ) | 0 | `approved` |
| Nợ 9.350.000đ | 9.350.000đ | 9.350.000đ | 0 (không cần chứng từ) | 0 | `approved` |
| Nợ 10.000.000đ | 10.000.000đ | 9.350.000đ | 0 | 650.000đ | `awaiting_settlement` |

- Cấn trừ **chỉ** xảy ra trong `approve` của yêu cầu trả phòng. Tiền hoàn chênh lệch giá của chuyển phòng **không** cấn trừ với nợ.
- Đền bù tài sản BQL nhập trong cùng lần `approve` cũng được tính vào nợ (làm giảm phần KTX chi trả) — BE tính lại sau khi có số đền bù nên `refund-preview` chỉ cho mức **tối đa**.

## 3. Trạng thái và vòng đời

```
PENDING ──approve──► AWAITING_SETTLEMENT ──(hết hoá đơn nợ)──► APPROVED ──(qua hết ngày trả phòng)──► vacatedAt được set
   │        └─────── (không còn hoá đơn nợ) ──────────────────► APPROVED
   └─reject──► REJECTED
```

| `status` | Ý nghĩa | Giường |
|---|---|---|
| `pending` | Chờ BQL duyệt | Sinh viên còn ở |
| `awaiting_settlement` | Đã duyệt, còn hoá đơn sinh viên chưa nộp | Sinh viên còn ở |
| `approved` + `vacatedAt = null` | Đã duyệt, hết ràng buộc tài chính, **chờ đến hết ngày trả phòng** | Sinh viên còn ở |
| `approved` + `vacatedAt != null` | Sinh viên đã rời phòng | Giường `available`, sinh viên `inactive` |
| `rejected` | BQL từ chối | Không đổi |

Chuyển sang "đã rời phòng" (`vacatedAt`) xảy ra khi:
1. Job định kỳ chạy **mỗi giờ** (phút thứ 5, giờ Việt Nam; cấu hình `app.room-checkout.finalize-cron`), hoặc
2. Có ai đó `GET` yêu cầu đó (đồng bộ lười, giống chuyển phòng), hoặc
3. BQL bấm `force-complete` (giải phóng ngay).

Khi rời phòng: giải phóng giường, `Student.status = inactive`, `roomNumber = null`, `endDate = expectedCheckoutDate`, ghi `ResidencyRecord` loại `checkout`, đóng biên bản nhận phòng còn treo (`CANCELLED`).

## 4. API

### 4.1 Sinh viên — `/student/room-checkout-requests`

| Method | Path | Ghi chú |
|---|---|---|
| POST | `/student/room-checkout-requests` | Tạo yêu cầu (body không đổi) |
| GET | `/student/room-checkout-requests` | Danh sách của tôi |
| GET | `/student/room-checkout-requests/{id}` | Chi tiết |

**Ràng buộc khi tạo (mới):**
- `expectedCheckoutDate` **không được ở quá khứ** → `400`.
- Đã có yêu cầu `pending` → `409` "Bạn đã có 1 yêu cầu trả phòng đang chờ duyệt".
- Còn yêu cầu trả phòng chưa hoàn tất (`awaiting_settlement`, hoặc `approved` nhưng chưa rời phòng) → `409`.
- Đang có yêu cầu **chuyển phòng** `pending` / `awaiting_settlement` → `409`.
- Ngược lại: đang có yêu cầu trả phòng chưa hoàn tất thì **không tạo được yêu cầu chuyển phòng** (`409`).

Thanh toán hoá đơn (`POST /student/bills/{id}/payment`) sẽ tự đồng bộ yêu cầu `awaiting_settlement` của sinh viên: hết nợ thì chuyển sang `approved`. FE chỉ cần gọi lại `GET` chi tiết.

### 4.2 BQL — `/management/room-checkout-requests`

| Method | Path | Quyền | Ghi chú |
|---|---|---|---|
| GET | `/management/room-checkout-requests?page=&size=&keyword=&status=&building=&room=` | `tra_phong.xem` | `status` nhận thêm `awaiting_settlement` |
| GET | `/management/room-checkout-requests/{id}` | `tra_phong.xem` | |
| **GET** | **`/{id}/asset-checklist`** | `tra_phong.xem` | **Mới.** Tài sản phòng đang ở kèm `checkInBaseline` (giống chuyển phòng) |
| **GET** | **`/{id}/refund-preview`** | `tra_phong.xem` | **Mới.** Xem trước tiền hoàn, chỉ khi `pending` (`409` nếu đã xử lý) |
| PUT | `/{id}/approve` | `tra_phong.xu_ly` | **Body mở rộng** (mục 4.3) |
| PUT | `/{id}/reject` | `tra_phong.xu_ly` | Body `{ "note": "..." }` — không đổi |
| **PUT** | **`/{id}/force-complete`** | `tra_phong.xu_ly` | **Mới.** Body `{ "reason": "..." }` (bắt buộc, ≤ 500 ký tự) |

`force-complete` chỉ dùng cho yêu cầu `awaiting_settlement` hoặc `approved` chưa rời phòng: giải phóng giường ngay dù còn nợ hoặc chưa đến ngày trả phòng. Nợ vẫn giữ trên hệ thống.

#### `GET /{id}/refund-preview`

```json
{
  "refundAmount": 9350000,
  "monthlyRentPrice": 1700000,
  "usedMonths": 0.5,
  "remainingMonths": 5.5,
  "totalMonths": 6,
  "expectedCheckoutDate": "2026-10-05",
  "outstandingDebt": 250000,
  "debtOffsetAmount": 250000,
  "refundPayoutAmount": 9100000,
  "remainingDebtAfterOffset": null
}
```

- `refundAmount` (gộp, trước cấn trừ) là `null` nếu không có khoản hoàn (>0).
- `usedMonths` / `remainingMonths` / `totalMonths` là `null` nếu không có dữ liệu để tính.
- `outstandingDebt`: tổng hoá đơn sinh viên còn nợ ở thời điểm xem (**chưa gồm** đền bù BQL sẽ nhập lúc duyệt).
- `debtOffsetAmount = min(refundAmount, outstandingDebt)`, `refundPayoutAmount = max(0, refundAmount − outstandingDebt)`, `remainingDebtAfterOffset = max(0, outstandingDebt − refundAmount)`; mỗi số là `null` khi bằng 0.
- **Cần chứng từ khi `refundPayoutAmount − đền bù BQL nhập thêm > 0`.** `refundPayoutAmount` ở preview là mức tối đa (đền bù nhập thêm chỉ làm nó giảm), nên `refundPayoutAmount = null` nghĩa chắc chắn không cần chứng từ.

### 4.3 `PUT /{id}/approve` — body

```json
{
  "note": "Đã kiểm tra phòng",
  "assetEvaluations": [
    {
      "assetId": "AST-04",
      "status": "issue",
      "issueType": "damaged",
      "note": "Mặt bàn nứt",
      "evidenceAttachmentIds": ["3d2b1a0c-..."],
      "costAmount": 350000,
      "costResponsibility": "student"
    }
  ],
  "extraCharges": [],
  "refunded": true,
  "refundProofAttachmentIds": ["9f8e7d6c-..."],
  "refundNote": "Chuyển khoản VCB, mã GD FT26091200123"
}
```

| Field | Ghi chú |
|---|---|
| `assetEvaluations` | Tài sản không nhắc tới mặc định `ok`. Cấu trúc y hệt luồng chuyển phòng. `issueType`: `damaged \| missing \| notWorking \| abnormal`. `costResponsibility`: `student \| dormitory \| none` |
| `extraCharges` | Giữ để tương thích (khoản phát sinh nhập tay). Mỗi phần tử cần `title` và `amount > 0` |
| `refunded`, `refundProofAttachmentIds`, `refundNote` | **Bắt buộc** khi sau cấn trừ KTX còn phải chi trả sinh viên (`refundPayoutAmount > 0`): `refunded = true` + ≥ 1 chứng từ (tối đa 5, không trùng, đã upload qua `POST /attachments`). `refundNote` ≤ 300 ký tự. **Bị bỏ qua** khi không có khoản chi trả (không có tiền hoàn hoặc đã cấn trừ hết) |

Kết quả `approve`:

| Tình huống | Kết quả |
|---|---|
| Sau cấn trừ KTX còn phải chi trả nhưng thiếu chứng từ / `refunded != true` | `400`, **không ghi gì** |
| Chứng từ không tồn tại / > 5 / trùng | `400` |
| Sau cấn trừ sinh viên **vẫn còn nợ** (nợ > tiền hoàn) | `awaiting_settlement`, chỉ còn phần nợ dư |
| Sau cấn trừ không còn nợ | `approved`; nếu đã qua ngày trả phòng dự kiến thì rời phòng ngay, không thì chờ đến hết ngày đó |

Hoá đơn đền bù sinh ra: `billType = "checkoutSettlement"`, chỉ khi `costResponsibility = "student"` và `costAmount > 0`.

### 4.4 Response `RoomCheckoutRequestResponse` — field mới (không breaking)

| Field | Ý nghĩa |
|---|---|
| `status` | Thêm giá trị `"awaiting_settlement"` |
| `assetEvaluations[]` | Kết quả kiểm tra tài sản (`assetId, assetCode, assetName, status, issueType, note, evidence[], costAmount, costResponsibility`) |
| `assetInspectionCompletedAt` | Thời điểm BQL kiểm tra xong |
| `compensationAmount` | Tổng đền bù sinh viên phải chịu (`null` nếu không có) |
| `rentRefundAmount` | Tiền thuê KTX hoàn cho sinh viên, **gộp trước cấn trừ** (`null` nếu không có) |
| `debtOffsetAmount` | Phần tiền hoàn đã cấn trừ vào nợ (`null` nếu không có) |
| `refundPayoutAmount` | Phần KTX thực chi cho sinh viên sau cấn trừ, có chứng từ (`null` nếu không có) |
| `monthlyRentPrice`, `usedMonths`, `remainingMonths`, `totalMonths` | Thành phần công thức, để hiển thị "1.700.000đ/tháng × 5,5 tháng" |
| `refundConfirmed`, `refundConfirmedBy`, `refundConfirmedAt` | Xác nhận đã chi trả phần còn lại (chỉ `true` khi `refundPayoutAmount > 0`) |
| `refundProofs[]` | Chứng từ hoàn trả (`AttachmentSummary[]`, luôn là mảng) |
| `settlementRequired` | Có hoá đơn sinh viên phải nộp |
| `forcedCompletionNote/By/At` | Thông tin `force-complete` |
| `vacatedAt` | Thời điểm sinh viên thật sự rời phòng; `null` = chưa |
| `history[]` | Thêm mốc `awaiting_settlement` và `vacated` |

**Field cọc đã ngừng dùng** (giữ để không vỡ FE): `depositAmount = 0`, `depositRefundAmount = 0`, `remainingDebtAfterDeposit = outstandingDebt`. FE nên ẩn các dòng "Tiền cọc" trong màn quyết toán.

## 5. Việc FE cần làm

**Trang BQL (chi tiết/duyệt yêu cầu trả phòng)**
1. Khi mở modal duyệt: gọi `GET /{id}/asset-checklist` → form tick từng tài sản (`ok`/`issue`, ảnh, chi phí, người chịu). Hiển thị `checkInBaseline` để BQL thấy hư hỏng sinh viên đã báo lúc nhận phòng và không tính đền bù khoản đó.
2. Gọi `GET /{id}/refund-preview`. Hiển thị bảng: tiền hoàn (`refundAmount`, công thức `monthlyRentPrice × remainingMonths`) − nợ (`outstandingDebt` + đền bù BQL đang nhập) = **KTX chi trả** hoặc **sinh viên còn nợ**. FE tự tính lại phần này khi BQL nhập đền bù: `payout = max(0, refundAmount − outstandingDebt − đền bù)`. Nếu `payout > 0` → bắt buộc upload chứng từ (PNG/JPG/PDF, tối đa 5) + tick xác nhận + ghi chú tuỳ chọn (dùng lại modal hoàn trả của chuyển phòng), nút Duyệt chỉ bật khi có ≥ 1 chứng từ và đã tick. Nếu `payout = 0` thì duyệt thẳng, không cần chứng từ. BE là nguồn sự thật.
3. Preview không phải nguồn sự thật: nếu `approve` trả `400` vì thiếu chứng từ, hiện lỗi và tải lại preview. Sau `approve`, hiển thị `debtOffsetAmount` ("Đã cấn trừ vào nợ") và `refundPayoutAmount`.
4. Thêm nút **"Xác nhận hoàn tất ngoài quy trình"** (`force-complete`, bắt buộc lý do) cho trạng thái `awaiting_settlement` và `approved` chưa rời phòng.
5. Bộ lọc trạng thái thêm `awaiting_settlement`.

**Trang sinh viên ("Yêu cầu của tôi" / Bills)**
1. Chọn ngày trả phòng: chặn ngày quá khứ ở UI (BE vẫn trả `400`).
2. Chi tiết yêu cầu: hiển thị theo `status`/`vacatedAt`:
   - `awaiting_settlement`: "Vui lòng thanh toán các hoá đơn còn nợ" + danh sách `bills` chưa `paid`.
   - `approved` + `vacatedAt = null`: "Đã duyệt. Bạn có thể ở đến hết ngày {expectedCheckoutDate}."
   - `approved` + `vacatedAt != null`: "Đã trả phòng".
3. Hiển thị `rentRefundAmount` + dòng giải thích `monthlyRentPrice × remainingMonths`; `debtOffsetAmount` ("đã cấn trừ vào nợ"); `refundPayoutAmount` + `refundProofs` (chứng từ hoàn tiền) khi có. Hoá đơn được cấn trừ hiện là `paid` với phương thức "Cấn trừ tiền hoàn trả phòng"; hoá đơn bị cấn trừ một phần có `amount` đã giảm.
4. Xử lý `409` khi tạo yêu cầu do đang có yêu cầu chuyển phòng / trả phòng chưa hoàn tất (và ngược lại ở form chuyển phòng).
5. Danh sách "Yêu cầu của tôi": thêm nhãn cho `awaiting_settlement`.

## 6. Dữ liệu và triển khai

- Migration: `src/main/resources/database/room_checkout_settlement_schema.sql`. Prod chạy `ddl-auto=validate` nên **phải chạy trước khi deploy**. Script:
  - nới CHECK constraint `status` (thêm `AWAITING_SETTLEMENT`);
  - thêm cột vào `room_checkout_requests`;
  - tạo bảng `room_checkout_asset_evaluations`, `room_checkout_asset_evaluation_evidence`, `room_checkout_request_refund_proofs`;
  - **backfill `vacated_at`** cho các yêu cầu `APPROVED` cũ (chúng đã giải phóng giường lúc duyệt) để job định kỳ không xử lý lại.
- **Thứ tự deploy:** chạy migration → deploy BE → deploy FE. FE cũ vẫn dùng được các API cũ, nhưng khi có tiền hoàn thì BE chặn duyệt nếu thiếu chứng từ, nên nên deploy FE mới cùng lúc.
- Nhắc lại: cần đặt `DB_POOL_MAX_SIZE=5` và `DB_POOL_MIN_IDLE=1` trên server để tránh lỗi `EMAXCONNSESSION` của Supabase khi deploy.

## 7. Điểm cần chú ý / giả định

- **Ranh giới 15 ngày:** đúng 15 ngày lẻ tính **nửa tháng**; từ 16 ngày tính trọn 1 tháng (spec gốc chỉ nói "dưới 15" và "trên 15" nên ngày thứ 15 được xếp vào nửa tháng).
- **Ngày trả phòng tính là đã ở**, còn ở chuyển phòng thì ngày chuyển **không** tính (chuyển xong là rời phòng cũ ngay). Hai luồng khác nhau ở điểm này có chủ đích.
- **Cấn trừ chỉ ở trả phòng:** hoá đơn bị cấn trừ được đổi trực tiếp (`paid` hoặc giảm `amount`), không có bút toán riêng. Hoá đơn bị giảm `amount` mất số gốc (chỉ còn ghi trong tiêu đề).
- Nợ tính cả hoá đơn của các luồng khác (chi phí sửa chữa, đền bù chuyển phòng...) — chúng bị cấn trừ khi sinh viên trả phòng.
- **Hoá đơn tạo sau lúc duyệt** không chặn việc hoàn tất yêu cầu (chỉ hoá đơn tạo trước hoặc tại lúc duyệt mới được tính).
- Yêu cầu trả phòng cũ đã `approved` trước thay đổi này được coi là đã rời phòng (backfill), không có `assetEvaluations`/`refundProofs`.

## 8. Checklist test

**Công thức (đã có test đơn vị)**
- [x] 0 ngày → 0; 1–15 ngày lẻ → 0.5; 16+ ngày → 1; tháng nguyên + phần lẻ; chặn trần bằng `totalMonths`.

**Cần test tay / tích hợp**
- [ ] Tạo yêu cầu với ngày quá khứ → `400`; đang có yêu cầu chuyển phòng `pending` → `409`; đang có yêu cầu trả phòng thì tạo chuyển phòng → `409`.
- [ ] `refund-preview` khớp số `approve` (cùng ngày). Yêu cầu không còn `pending` → `409`.
- [ ] `approve` có tiền hoàn lớn hơn nợ, không chứng từ → `400`, không có `Bill`, không có `assetEvaluations`, hoá đơn cũ chưa bị cấn trừ.
- [ ] Nợ 250.000đ, hoàn 9.350.000đ → hoá đơn nợ thành `paid` ("Cấn trừ tiền hoàn trả phòng"), `debtOffsetAmount = 250000`, `refundPayoutAmount = 9100000`, cần chứng từ cho 9.100.000đ.
- [ ] Nợ bằng đúng tiền hoàn → không cần chứng từ, `approved`, `refundPayoutAmount = null`.
- [ ] Nợ lớn hơn tiền hoàn → hoá đơn cũ nhất `paid`, hoá đơn kế bị giảm `amount`, yêu cầu `awaiting_settlement`; sinh viên nộp phần còn lại → `approved`.
- [ ] BQL nhập đền bù làm nợ vượt tiền hoàn → không cần chứng từ dù preview báo có `refundPayoutAmount`.
- [ ] Tiền hoàn chênh lệch giá của yêu cầu **chuyển phòng** không bị cấn trừ với nợ.
- [ ] `approve` có tiền hoàn + chứng từ, không còn nợ, `expectedCheckoutDate` ở tương lai → `approved`, `refundConfirmed = true`, `vacatedAt = null`, giường vẫn `occupied`, sinh viên vẫn `active`.
- [ ] Sau khi qua ngày trả phòng (job hoặc `GET`) → `vacatedAt` có giá trị, giường `available`, sinh viên `inactive`, có `ResidencyRecord` `checkout`, biên bản nhận phòng `PENDING` chuyển `CANCELLED`.
- [ ] `approve` có tài sản `issue` + `student` + `costAmount > 0` → có `Bill` đền bù, `status = awaiting_settlement`; sinh viên thanh toán hết → `approved`.
- [ ] Sinh viên còn hoá đơn bảo trì cũ chưa nộp → `awaiting_settlement` dù không có đền bù.
- [ ] `force-complete` thiếu `reason` → `400`; hợp lệ → giải phóng giường ngay, nợ còn nguyên.
- [ ] `reject` không bị ảnh hưởng; `approve` lần 2 → `409`.
- [ ] Ngày trả phòng đã qua lúc duyệt → rời phòng ngay trong response `approve`.
- [ ] Yêu cầu cũ (đã `approved` trước migration) → `vacatedAt` đã backfill, job không xử lý lại, giường không bị đổi.
- [ ] Chạy migration lên DB prod-like (`ddl-auto=validate`) → app khởi động được.
