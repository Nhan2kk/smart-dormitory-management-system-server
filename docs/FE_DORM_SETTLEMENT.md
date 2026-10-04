# Trả phòng, công nợ và đăng ký lại KTX — tài liệu cho Frontend

## 1. Tóm tắt nghiệp vụ

1. Sinh viên gửi yêu cầu trả phòng, BQL duyệt.
2. Nếu sinh viên còn công nợ (hóa đơn `PENDING`/`FAILED`), yêu cầu ở trạng thái `awaiting_settlement`.
   FE hiện thông báo **"Chưa hoàn tất công nợ"** kèm nút dẫn tới trang công nợ.
3. Khi sinh viên thực sự rời phòng (hết ngày trả phòng dự kiến, hoặc BQL "hoàn tất ngoài quy trình"):
   - Đăng ký KTX cũ chuyển sang `COMPLETED`, nên không còn chặn đăng ký mới.
   - Nếu còn nợ, hồ sơ sinh viên ghi `dormFinancialStatus = "unsettled"` (chưa hoàn tất thủ tục tiền).
4. Sinh viên `unsettled` đăng ký KTX sẽ bị chặn (HTTP 409) cho tới khi trả hết nợ.
5. Trả hết nợ thì `dormFinancialStatus` về `"cleared"` và đăng ký lại được.

## 2. Thay đổi API

### 2.1 Yêu cầu trả phòng (`RoomCheckoutRequestResponse`)

Áp dụng cho `GET /student/room-checkout-requests...` và API phía quản lý. Có hai trường mới:

| Trường | Kiểu | Ý nghĩa |
|---|---|---|
| `settlementMessage` | string \| null | `"Chưa hoàn tất công nợ"` khi `status = awaiting_settlement` và còn nợ. Ngược lại là `null`. |
| `settlementActionPath` | string \| null | `"/student/debts"`, chỉ có khi `settlementMessage != null`. |

FE: nếu `settlementMessage` khác null thì hiện banner cảnh báo cùng nút "Thanh toán công nợ" điều hướng tới `settlementActionPath`.

### 2.2 Thông tin sinh viên (`StudentResponse`)

Trường mới `dormFinancialStatus`: `"cleared"` | `"unsettled"`.

- `unsettled`: sinh viên đã rời KTX nhưng chưa hoàn tất thủ tục tiền. Nên hiện nhãn "Chưa hoàn tất công nợ" ở hồ sơ sinh viên (trang quản lý và trang cá nhân).
- `cleared`: không có vấn đề.

### 2.3 Đăng ký KTX — `POST /student/registrations`

Nếu sinh viên đang `unsettled` và vẫn còn nợ, API trả:

```json
{
  "timestamp": "...",
  "status": 409,
  "error": "Conflict",
  "message": "Chưa hoàn tất công nợ: vui lòng thanh toán các khoản nợ từ lần ở trước để đăng ký lại KTX",
  "path": "/student/registrations",
  "code": "DORM_DEBT_UNSETTLED",
  "actionPath": "/student/debts"
}
```

FE: khi `code === "DORM_DEBT_UNSETTLED"`, hiện thông báo từ `message` kèm nút điều hướng tới `actionPath`.
Có thể kiểm tra trước bằng `dormFinancialStatus` của sinh viên để ẩn hoặc vô hiệu nút đăng ký.

### 2.4 Thay đổi chung cho response lỗi (`ApiErrorResponse`)

Có hai trường tùy chọn là `code` và `actionPath`. Chúng bị bỏ khỏi JSON khi `null`, nên các lỗi cũ không đổi.

### 2.5 Trạng thái đăng ký mới

`RegistrationStatus` có thêm `COMPLETED`: sinh viên đã trả phòng xong. FE cần xử lý giá trị này ở màn danh sách và chi tiết đăng ký
(ví dụ nhãn "Đã trả phòng") và bộ lọc `status` (`GET /management/registrations?status=COMPLETED`).

## 3. Thông báo (notification)

Các thông báo do BE tự gửi. FE dùng `path` trong thông báo để điều hướng khi bấm.

| Thời điểm | Người nhận | Tiêu đề | Loại | Path |
|---|---|---|---|---|
| BQL duyệt trả phòng, còn nợ | Sinh viên | Chưa hoàn tất công nợ | WARNING | `/student/debts` |
| Sinh viên rời KTX mà còn nợ | Sinh viên | Chưa hoàn tất công nợ | WARNING | `/student/debts` |
| Sinh viên rời KTX mà còn nợ | Nhân viên/Admin | Sinh viên chưa hoàn tất thủ tục tiền | WARNING | `/students` (*) |
| Sinh viên trả hết nợ sau khi rời KTX | Sinh viên | Đã hoàn tất công nợ | SUCCESS | `/student/register-dorm` |

(*) Đường dẫn phía nhân viên là tạm. Hãy báo BE nếu route thực tế khác.

## 4. Việc FE cần làm

- [ ] Trang chi tiết yêu cầu trả phòng: hiện banner và nút theo `settlementMessage` / `settlementActionPath`.
- [ ] Trang đăng ký KTX: xử lý lỗi 409 `DORM_DEBT_UNSETTLED` và nút tới `actionPath`.
- [ ] Hồ sơ sinh viên: hiện nhãn theo `dormFinancialStatus`.
- [ ] Nhãn và bộ lọc cho trạng thái đăng ký `COMPLETED`.
- [ ] Modal hoàn tiền: thông tin sinh viên, tài khoản ngân hàng, nút copy số tài khoản (mục 5).
- [ ] Modal tạo yêu cầu chuyển phòng: checkbox xác nhận chênh lệch, gửi `priceDifferenceAcknowledged` (mục 6).
- [ ] Kiểm tra route `/student/debts` và `/student/register-dorm` khớp với route thực tế.

## 5. Modal hoàn tiền (trả phòng và chuyển phòng)

### 5.1 Thông tin hiển thị

Mọi response liên quan hoàn tiền có thêm object người nhận `RefundRecipientResponse`:

```json
{
  "studentId": "...", "studentCode": "22715701", "fullName": "Hồ Quang Nhân",
  "faculty": "Kỹ thuật điện", "className": "2019-2020",
  "phone": "0900000012", "email": "qnh19072004@gmail.com",
  "accountHolder": "...", "accountNumber": "...", "bankName": "...", "bankBranch": "..."
}
```

| API | Trường chứa object |
|---|---|
| `GET /management/room-checkout-requests/{id}/refund-preview` | `recipient` |
| Chi tiết yêu cầu trả phòng (`RoomCheckoutRequestResponse`) | `refundRecipient` |
| `GET /management/room-transfer-requests/{id}/price-preview`, `GET /student/room-transfer-requests/{id}/price-preview` và `GET /student/room-transfer-requests/price-preview?desiredRoomId=` | `recipient` |
| Chi tiết yêu cầu chuyển phòng (`RoomTransferRequestResponse`) | `refundRecipient` |

Các trường tài khoản có thể là `null` nếu sinh viên chưa cập nhật. FE nên hiện cảnh báo "Sinh viên chưa cập nhật tài khoản ngân hàng".

FE làm trong modal:
- Khối **Thông tin sinh viên**: họ tên, mã SV, khoa, lớp, số điện thoại, email. Dùng `recipient` / `refundRecipient`.
- Khối **Tài khoản nhận tiền**: chủ tài khoản, số tài khoản, ngân hàng, chi nhánh. Số tài khoản có **nút Copy** (`navigator.clipboard.writeText`).
- Khối **Thông tin phòng hiện tại** và **Thông tin yêu cầu**: vẫn dùng các trường sẵn có của request.
  - Trả phòng: `building`, `floor`, `room`, `bed`, `expectedCheckoutDate`, `reason`.
  - Chuyển phòng: `currentLocation`, `desiredLocation`, `reason`.
- Khi xem lại sau khi hoàn tiền, vẫn hiện đủ các khối trên.

### 5.2 Ghi log và thông báo khi hoàn tiền

BE tự làm khi BQL xác nhận hoàn tiền, nên FE không cần gọi API riêng:
- **Log hệ thống** (`audit_logs`, category `REFUND`, action `HOAN_TIEN_TRA_PHONG` / `HOAN_TIEN_CHUYEN_PHONG`).
  Log lưu người thực hiện (tên, username, vai trò), thời điểm (`occurredAt`), số tiền, số chứng từ, ngân hàng và số tài khoản nhận.
- Trong request vẫn có `refundConfirmed`, `refundConfirmedBy`, `refundConfirmedAt`. Hiển thị "Hoàn tiền bởi X lúc Y".
- **Thông báo** gửi cho cả **sinh viên** ("Hoàn tiền thành công") và **Admin**.
  Path sinh viên: `/student/requests?kind=roomCheckout|roomTransfer&id=...`. Path admin: `/requests/room-checkouts?id=...` hoặc `/requests/room-transfers?id=...`.

Thời điểm xác nhận hoàn tiền:
- Trả phòng: lúc BQL duyệt, khi còn `refundPayoutAmount > 0` sau cấn trừ nợ.
- Chuyển phòng: lúc duyệt (phòng mới rẻ hơn), hoặc qua `PUT .../{id}/mark-refunded` (yêu cầu cũ).

## 6. Chuyển phòng: sinh viên xác nhận khoản chênh lệch

Khi tạo yêu cầu, nếu giá phòng mới khác giá phòng cũ (`priceDifferenceAmount` hoặc `refundAmount` trong price-preview khác `null`),
modal hiển thị chênh lệch kèm **checkbox xác nhận**:
- Chênh lệch dương: "Tôi xác nhận sẽ thanh toán thêm X đ".
- Chênh lệch âm: "Tôi xác nhận sẽ nhận hoàn X đ".

Chưa tick thì **không cho bấm Gửi yêu cầu**.

Request tạo yêu cầu có thêm trường (cả hai API):
- `POST /student/room-transfer-requests`
- API tạo yêu cầu chuyển phòng từ biên bản nhận phòng: `POST /student/check-in/{id}/room-transfer-request`

```json
{ "...": "...", "priceDifferenceAcknowledged": true }
```

Nếu có chênh lệch mà gửi `false` hoặc thiếu, API trả 400:

```json
{ "status": 400, "message": "Vui lòng xác nhận sẽ thanh toán thêm 1200000đ tiền chênh lệch phòng trước khi gửi yêu cầu",
  "code": "PRICE_DIFFERENCE_NOT_ACKNOWLEDGED" }
```

Không có chênh lệch thì checkbox không cần hiển thị và có thể bỏ trường này.

BQL chỉ duyệt được khi sinh viên đã xác nhận. Nếu chưa, API duyệt trả 409 với cùng `code`. Nó chỉ xảy ra với dữ liệu bất thường.

Response chi tiết yêu cầu có thêm 3 trường để hiển thị "Sinh viên đã xác nhận":
`priceDifferenceAcknowledged`, `priceDifferenceAcknowledgedAt`, `acknowledgedPriceDifference` (dương = nộp thêm, âm = nhận hoàn).

Thông báo:
- BQL nhận "Yêu cầu chuyển phòng mới", nội dung kèm số tiền sinh viên đã xác nhận.
- Sinh viên nhận "Đã ghi nhận xác nhận chênh lệch tiền phòng" (chỉ khi có chênh lệch).

## 7. Ghi chú cho BE / DevOps

- Chạy migration `src/main/resources/database/dorm_settlement_schema.sql` trước khi deploy.
  Script này thêm cột `students.dorm_financial_status`, mở rộng ràng buộc `registrations.status` và chuyển dữ liệu cũ.
- Chạy migration `src/main/resources/database/room_transfer_price_ack_schema.sql`. Script này thêm 3 cột xác nhận chênh lệch
  vào `room_transfer_requests` và đánh dấu các yêu cầu đang `PENDING` cũ là đã xác nhận.
- Hai điều kiện (nợ còn lại; đã rời KTX) được kiểm tra lại mỗi khi sinh viên thanh toán hóa đơn
  (`POST /student/bills/{id}/payment`), nên FE không cần gọi thêm API để "làm mới" trạng thái.
