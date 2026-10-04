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
- [ ] Kiểm tra route `/student/debts` và `/student/register-dorm` khớp với route thực tế.

## 5. Ghi chú cho BE / DevOps

- Chạy migration `src/main/resources/database/dorm_settlement_schema.sql` trước khi deploy.
  Script này thêm cột `students.dorm_financial_status`, mở rộng ràng buộc `registrations.status` và chuyển dữ liệu cũ.
- Hai điều kiện (nợ còn lại; đã rời KTX) được kiểm tra lại mỗi khi sinh viên thanh toán hóa đơn
  (`POST /student/bills/{id}/payment`), nên FE không cần gọi thêm API để "làm mới" trạng thái.
