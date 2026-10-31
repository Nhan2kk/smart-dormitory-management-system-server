# Hướng dẫn test 5 luồng sinh viên bằng Postman

Thư mục này chứa 1 Postman Collection + 1 Environment đã dựng sẵn, tự động chạy tuần tự cả 5 luồng
(Đăng ký KTX → Nhận phòng → Chuyển phòng → Hỗ trợ & bảo trì → Trả phòng) và tự truyền id/token giữa
các bước, khớp với API mô tả trong [`STUDENT_FLOWS_FE_INTEGRATION.md`](../STUDENT_FLOWS_FE_INTEGRATION.md).

## 1. Import vào Postman

1. Mở Postman → **Import** → kéo thả 2 file:
   - `SDMS-Student-Flows.postman_collection.json`
   - `SDMS-Local.postman_environment.json`
2. Góc trên phải Postman, chọn environment **"SDMS - Local"** làm environment đang active.

## 2. Chạy backend

```bash
./mvnw spring-boot:run
```

Mặc định app chạy ở `http://localhost:8080`, context path `/api/sdms/v1` → khớp sẵn với biến
`base_url` trong environment. Nếu bạn chạy ở cổng khác, sửa `base_url` trong environment.

## 3. Điền tài khoản đăng nhập

Mở environment **"SDMS - Local"**, điền:

| Biến | Ý nghĩa | Ví dụ |
|---|---|---|
| `student_username` | Tài khoản sinh viên dùng để test | `sv001` |
| `student_password` | Mật khẩu của tài khoản đó | *(bạn tự biết/tự tạo)* |
| `staff_username` | Tài khoản nhân viên/admin để duyệt yêu cầu | `employee01` hoặc `admin` |
| `staff_password` | Mật khẩu tài khoản đó | *(bạn tự biết/tự tạo)* |

> Lưu ý: file `seed.sql` seed sẵn các tài khoản `admin`, `employee01`, `sv001`...`sv010` nhưng dùng
> chung 1 `password_hash` mà mình **không có mật khẩu gốc**. Nếu bạn không nhớ mật khẩu của các tài
> khoản seed này, xem mục 6 bên dưới để tự đặt mật khẩu mới bằng `psql` hoặc tạo tài khoản test
> riêng.

Các biến còn lại (`*_token`, `*_id`, `building_id`, `room_transfer_request_id`...) **để trống** —
các request trong collection tự động điền qua tab **Tests** khi bạn chạy, không cần đụng tay vào.

## 4. Chạy toàn bộ (khuyến nghị lần đầu)

Chuột phải vào collection **"SDMS - Student Self-Service Flows"** → **Run collection** → chọn
đúng environment **SDMS - Local** → **Run**. Postman sẽ chạy lần lượt từng folder theo đúng thứ tự
đánh số `00 → 08`, mỗi request có sẵn `pm.test(...)` để bạn thấy pass/fail ngay trong bảng kết quả.

Hoặc chạy tay từng request theo đúng thứ tự folder (khuyến nghị nếu muốn xem response chi tiết
từng bước).

## 5. Thứ tự & những gì mỗi folder làm

| Folder | Nội dung |
|---|---|
| `00 - Auth` | Đăng nhập sinh viên + nhân viên, lưu `student_token`/`staff_token` |
| `01 - Tim phong/giuong trong` | Gọi `GET /rooms`, tự quét tìm 1 giường `available` (vị trí A — dùng để đăng ký) và 1 giường khác (vị trí B — dùng làm nơi muốn chuyển đến) |
| `02 - Dang ky KTX` | Tạo đăng ký → thanh toán → **nhân viên duyệt** → tự tạo hồ sơ lưu trú + biên bản nhận phòng |
| `03 - Nhan phong` | Lấy biên bản nhận phòng vừa tự sinh, đánh giá tài sản (1 cái OK, 1 cái báo sự cố nếu phòng có ≥ 2 tài sản), submit — tự sinh 1 yêu cầu bảo trì nếu có sự cố |
| `04 - Yeu cau chuyen phong` | Sinh viên tạo yêu cầu chuyển sang vị trí B → nhân viên duyệt → giường cũ nhả ra, giường mới occupied |
| `05 - Yeu cau ho tro & bao tri` | Sinh viên tự tạo thêm 1 yêu cầu mới; nhân viên duyệt cả yêu cầu tự sinh ở bước 03 (nếu có) lẫn yêu cầu tự tạo ở đây |
| `06 - Ho so luu tru & Yeu cau cua toi` | Xem nơi ở hiện tại (`GET /residency-records/me` — phải phản ánh đúng phòng mới sau khi chuyển phòng), xem trang tổng hợp `GET /me/requests` |
| `07 - Yeu cau tra phong` | **Chạy sau cùng** vì duyệt xong sẽ kết thúc lưu trú của sinh viên (giường nhả ra, hồ sơ đóng) |
| `08 - Dinh kem` | Upload 1 file bất kỳ lên Cloudinary, `url` trả về là link CDN Cloudinary tuyệt đối, xem thử trực tiếp (không cần token). Cần backend đã cấu hình `CLOUDINARY_CLOUD_NAME`/`CLOUDINARY_API_KEY`/`CLOUDINARY_API_SECRET`, nếu không sẽ nhận `503`. |

## 6. Xử lý các tình huống thường gặp

- **`401 Unauthorized` ngay ở bước Login** → sai mật khẩu, hoặc chưa điền `student_password`/
  `staff_password`. Không biết mật khẩu seed thì tự đặt lại bằng cách chạy trực tiếp trên DB của
  bạn (không phải DB chia sẻ của team):

  ```sql
  -- Hash bcrypt của chuỗi "Test@12345", cost 12 — dùng psql hoặc bất kỳ client SQL nào bạn có quyền:
  UPDATE users SET password_hash = '$2b$12$dylU1Bxp6qZrQGxJLRkZ8eVAys5VfcTbvDP64lmaGc94rWIbxDKfi'
  WHERE username IN ('sv001', 'employee01');
  ```

  Sau đó đăng nhập bằng mật khẩu `Test@12345`. **Không chạy lệnh này trên database dùng chung của
  cả team** trừ khi đã thống nhất trước.
- **`403 Forbidden` khi gọi API duyệt (`/approve`, `/reject`)** → `staff_token` đang là token của
  tài khoản role `STUDENT`. Kiểm tra lại `staff_username` phải là tài khoản `ADMIN`/`EMPLOYEE`.
- **Bước "Tim vi tri A/B" báo lỗi "Khong tim thay giuong trong"** → toàn bộ 50 phòng đầu tiên đã
  full chỗ. Tăng `size` trong URL của 2 request đó (ví dụ `size=200`), hoặc dọn bớt dữ liệu test cũ.
- **`409 Conflict` khi tạo đăng ký/yêu cầu** → tài khoản sinh viên đang test đã có 1 đăng ký/yêu cầu
  `pending` từ lần chạy trước chưa xử lý xong. Dùng `GET /registrations/me`,
  `GET /room-transfer-requests/me`... để tìm và tự hủy/duyệt/từ chối bản ghi cũ trước khi chạy lại,
  hoặc đổi sang 1 tài khoản sinh viên khác (`sv002`, `sv003`...) cho lần chạy tiếp theo.
- **Bước "Duyet yeu cau tu nhan phong (Staff, neu co)" trả `404`** → bình thường, nghĩa là phòng
  được chọn ở bước 01 không có tài sản nào (hoặc bạn không đánh dấu tài sản nào là `issue`), nên
  không có yêu cầu bảo trì nào tự sinh ra để duyệt. Bỏ qua bước này.
- **Muốn chạy lại từ đầu với cùng 1 tài khoản** → phải xử lý hết các bản ghi `pending` còn tồn đọng
  của tài khoản đó trước (hủy đăng ký/yêu cầu cũ), vì mỗi loại chỉ cho phép tối đa 1 bản ghi đang
  hoạt động/`pending` tại một thời điểm.

## 7. Test thủ công 1 API bất kỳ (không cần chạy cả collection)

Mở request tương ứng trong collection, chỉnh `body`/`query param` theo ý muốn, bấm **Send**. Mọi
request đã có sẵn header `Authorization: Bearer {{student_token}}` hoặc `{{staff_token}}` — chỉ
cần đã chạy qua `00 - Auth` ít nhất 1 lần trong phiên làm việc hiện tại.

## Cập nhật quản lý 31/10/2026

Collection `SDMS-Management-Updates.postman_collection.json` bổ sung loại phòng/giá, xóa phòng an toàn, nhân viên, import và AI đọc DB. Đặt biến trong collection và chạy từng request trên DB thử; các request `[GHI]` sửa dữ liệu. Xem [hướng dẫn tích hợp](../FE_MANAGEMENT_UPDATES_INTEGRATION.md) để chạy migration đúng thứ tự.
