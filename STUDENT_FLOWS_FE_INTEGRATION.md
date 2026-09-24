# Frontend Integration Guide — Luồng tự phục vụ của Sinh viên

> **Trạng thái tài liệu:** Toàn bộ API mô tả bên dưới **đã được backend hiện thực** (không còn là
> mock/yêu cầu). Tài liệu này thay thế bản nháp yêu cầu trước đó và mô tả đúng response thật của
> server, theo đúng phong cách `FE_STUDENT_INTEGRATION.md` và `FACILITIES_FE_INTEGRATION.md`.
>
> 5 luồng: **Đăng ký KTX → Nhận phòng → Yêu cầu chuyển phòng / Yêu cầu trả phòng / Yêu cầu hỗ trợ &
> bảo trì**. 3 luồng yêu cầu cuối đều có 2 phía (sinh viên tạo/theo dõi, nhân viên duyệt) và dùng
> chung 1 resource.

## 0. Có gì khác so với bản yêu cầu gốc (đọc trước khi tích hợp)

Trong lúc hiện thực, một số điểm "cần BE xác nhận" trong bản yêu cầu gốc đã được quyết định như
sau — FE cần theo đúng các điểm này:

1. **`id` chính là mã hiển thị**, không tách riêng UUID nội bộ và mã hiển thị như đề xuất ban đầu.
   Ví dụ: `REG-3F2A9B1C4D`, `YCCP-7F3A9B2C`, `YCCP-CI-1A2B3C4D`, `YCTP-9E8D7C6B`,
   `YCBT-4B3A2C1D`, `YCBT-CI-5D4C3B2A`. FE dùng thẳng giá trị `id` trả về để hiển thị và để gọi các
   API `GET/PUT .../{id}` tiếp theo — không cần trường `code` riêng.
2. **Vị trí mong muốn khi chuyển phòng dùng ID thật** (`desiredBuildingId/desiredFloorId/
   desiredRoomId/desiredBedId`), không dùng chuỗi tên tự do (`"Tòa B"`, `"B205"`...) như bản nháp —
   để BE khoá giường và validate tính khả dụng khi duyệt.
3. **Vị trí hiện tại** (`currentLocation` của yêu cầu chuyển phòng; `building/floor/room/bed` của
   yêu cầu trả phòng) do BE **tự tra từ hồ sơ lưu trú hiện tại** của sinh viên — sinh viên không
   cần và không thể tự nhập.
4. Đăng ký KTX bổ sung `POST /registrations/{id}/cancel` (sinh viên tự huỷ khi chưa duyệt) và
   `PUT /registrations/{id}/approve|reject` (nhân viên) — bản yêu cầu gốc chưa liệt kê 2 việc này
   dù trạng thái `paid` vốn được mô tả là "chờ BQL duyệt".
5. Giường được **giữ chỗ tạm** bằng trạng thái `bed.status = reserved` (giá trị mới, thêm vào cạnh
   `available/occupied/maintenance`) ngay khi tạo đăng ký, chuyển `occupied` khi đăng ký được duyệt,
   trả lại `available` khi bị từ chối/huỷ/hết hạn thanh toán.
6. `ResidencyRecord` (hồ sơ lưu trú) là **resource hoàn toàn mới**, tự sinh khi đăng ký/chuyển
   phòng/trả phòng được duyệt, đồng bộ luôn `Student.roomNumber`/`Student.status`. Xem mục 10.
7. `className` trong các bản ghi (chuyển phòng, trả phòng, hỗ trợ & bảo trì) lấy từ
   `Student.course` — hệ thống hiện không có khái niệm "lớp" tách riêng khỏi "khoá học".
8. Upload đính kèm lưu trên **Cloudinary** (không lưu trên đĩa server) — dùng chung tài khoản
   Cloudinary với module Quy định (`RegulationService`), khác folder (`sdms/attachments`). `url`
   trả về là **URL Cloudinary tuyệt đối** (`https://res.cloudinary.com/...`), dùng thẳng, **không**
   nối thêm `BASE_URL`. Ảnh (`kind: "image"`) được Cloudinary tối ưu/biến đổi tự động; tài liệu
   khác lưu dạng `raw`.
9. Trang "Yêu cầu của tôi" dùng **phương án A** — có endpoint tổng hợp `GET /me/requests`.
10. Khi duyệt yêu cầu hỗ trợ & bảo trì có gắn tài sản gốc (sinh ra từ nhận phòng), BE **tự động ghi
    lịch sử bảo trì** vào module Facilities Assets đã có sẵn (asset chuyển `condition = maintenance`).
11. **Đăng ký KTX không còn qua bước nhân viên xét duyệt.** `POST /registrations/{id}/pay` giờ tự
    hoàn tất luôn phần việc trước đây nằm ở `approve`: giường chuyển `occupied`, cập nhật
    `Student.roomNumber`/`Student.status`, sinh `ResidencyRecord` và biên bản nhận phòng — response
    trả về thẳng `status: "approved"`. FE thấy `status === 'approved'` sau khi gọi `pay` thì điều
    hướng ngay sang `/student/check-in`. `PUT /registrations/{id}/approve|reject` (nhân viên) vẫn
    còn API nhưng chỉ còn ý nghĩa xử lý các bản ghi cũ/ngoại lệ đang kẹt ở `paid`, không còn nằm
    trong luồng chính.
12. `ResidencyRecord` có thêm `code` (mã hồ sơ lưu trú hiển thị, dạng `RSDyyyyMMdd` + số thứ tự 3
    chữ số tăng dần từ `001`, reset theo ngày) và `studentCode` (snapshot từ `Student.studentCode`
    tại thời điểm ghi nhận) — xem mục 10.
13. **(Cập nhật 2026-09-10) Nghiệp vụ chi phí phát sinh & thanh toán** — yêu cầu hỗ trợ & bảo trì
    (mục 8) đổi hẳn luồng trạng thái để hỗ trợ chi phí sửa chữa/đền bù, và thêm resource `Bill`
    hoàn toàn mới (mục 9) dùng chung cho cả chi phí sửa chữa và quyết toán trả phòng:
    - `SupportMaintenanceStatus` đổi từ `pending/approved/rejected` thành
      `pending/received/repaired/completed/reopened/rejected`. Endpoint `PUT .../approve` **đã bị
      xoá**, thay bằng `PUT .../receive` (tiếp nhận) + `PUT .../repair` (đánh dấu đã sửa chữa, có
      thể kèm chi phí) + `PUT .../confirm` (sinh viên xác nhận kết quả). Nếu sinh viên không phản
      hồi trong `app.support-maintenance.auto-confirm-days` ngày (mặc định **7**) kể từ khi
      `repair`, BE **tự động chuyển `completed`** ở lần đọc tiếp theo (khi FE gọi `GET .../me`,
      `GET .../{id}` hoặc nhân viên gọi `GET /support-maintenance-requests`) — không cần polling
      riêng, cứ load lại danh sách/chi tiết là thấy trạng thái mới nhất.
    - Chi phí sửa chữa do sinh viên chịu (`costResponsibility: "student"`) tự sinh 1 `Bill`
      (`billType: "maintenanceCost"`), sinh viên thanh toán **bất kỳ lúc nào** qua
      `POST /bills/{id}/payment` — không cần chờ trả phòng.
    - `RoomCheckoutRequest.approve` (mục 7) giờ tính **quyết toán trả phòng**: đối chiếu tiền cọc
      (từ biên bản nhận phòng) với toàn bộ hoá đơn (`Bill`) của sinh viên còn chưa thanh toán, trả
      thêm `depositRefundAmount`/`remainingDebtAfterDeposit`. Nhân viên có thể kèm `extraCharges`
      trong body để ghi nhận hư hỏng/mất mát phát hiện lúc trả phòng.
    - **Mô phỏng thanh toán** — giống `POST /registrations/{id}/pay` đã có,
      `POST /bills/{id}/payment` **không** gọi cổng thanh toán thật, xác nhận thành công ngay lập
      tức và chuyển `status: "paid"`.
14. **(Cập nhật 2026-09-11)** `PUT /support-maintenance-requests/{id}/confirm` bổ sung
    `note`/`attachmentIds` cho **cả 2** trường hợp `done` lẫn `not_done` (trước đó `note` chỉ lưu
    khi `not_done`, và hoàn toàn chưa có ảnh minh chứng) — lưu vào
    `studentFeedbackNote`/`studentFeedbackAttachments`. Response của `SupportMaintenanceRequest`
    cũng trả kèm object `bill` đầy đủ (không chỉ `billId`) để trang quản trị hiển thị ngay trạng
    thái thanh toán mà không cần gọi thêm API — xem mục 8.1/8.2/8.3.
15. **(Cập nhật 2026-09-11 — tiếp)** `studentFeedbackNote`/`studentFeedbackAttachments` ở điểm 14
    bị **ghi đè** mỗi lần `confirm`, mất dữ liệu các lần `reopened` trước đó khi `reopenCount > 1`.
    Đã sửa: thêm `studentFeedbackHistory[]` (append-only, mỗi lần `confirm` thêm 1 phần tử, không
    xoá phần tử cũ) — xem mục 8.1/8.3. 3 field cũ **vẫn giữ nguyên** (chỉ phản ánh lần gần nhất) để
    không phá vỡ UI đang dùng chúng, nhưng trang admin nên đọc `studentFeedbackHistory` thay vì 3
    field đó để không mất lịch sử.
16. **(Cập nhật 2026-09-11 — tiếp)** `GET /me/requests` (mục 11) bổ sung `billId`/`billStatus` vào
    mỗi phần tử `StudentRequestSummary` — chỉ có giá trị với `kind: 'supportMaintenance'` hoặc
    `'roomCheckout'` (2 loại duy nhất sinh `Bill`), để trang danh sách dựng cột "Trạng thái thanh
    toán" mà không cần gọi thêm API chi tiết cho từng dòng.
17. **(Cập nhật 2026-09-12)** Viết lại toàn bộ luồng Chuyển phòng (mục 6) theo
    `quy-trinh-chuyen-phong.md`: BQL duyệt giờ kèm luôn kiểm tra tài sản phòng cũ
    (`GET .../asset-checklist`, body `approve` đổi hẳn cấu trúc), phát sinh chênh lệch tiền phòng
    (prorate) và/hoặc đền bù tài sản thành hoá đơn `roomTransferSettlement` — yêu cầu chuyển sang
    `awaiting_settlement`, **chưa đổi giường**, chờ tất toán trong `app.room-transfer.settlement-deadline-days`
    ngày (mặc định 3). Đổi giường thật chỉ xảy ra khi hết nợ tất toán (tự động ngay sau
    `POST /bills/{id}/payment` cuối cùng) hoặc BQL gọi `PUT .../force-complete` (ngoại lệ, có ghi
    log). Quá hạn mà chưa thanh toán → tự chuyển `expired`, nhả giường đích, không đổi phòng.
    `RoomTransferStatus` có thêm `awaiting_settlement`/`expired`. `GET /me/requests` giờ trả thêm
    `billId`/`billStatus` cho cả `kind: 'roomTransfer'`. **Không có cơ chế tiền cọc** trong toàn bộ
    luồng này (hệ thống chưa từng triển khai tiền cọc thực sự — xem `quy-trinh-chuyen-phong.md` mục
    10). Đây là **breaking change** cho body `PUT /room-transfer-requests/{id}/approve` — FE cần cập
    nhật theo mục 6.4 trước khi dùng bản BE mới.
18. **(Cập nhật 2026-09-13)** Chênh lệch giá phòng chuyển phòng (mục 6.5, điểm 17) giờ tính **cả 2
    chiều** thay vì chỉ tính khi phòng mới đắt hơn: nếu phòng mới **rẻ hơn**, `RoomTransferRequest`
    trả thêm `refundAmount`/`refundConfirmed`/`refundConfirmedBy`/`refundConfirmedAt` — KTX phải
    hoàn trả lại cho sinh viên, không sinh `Bill` (không có "hoá đơn âm"). BQL xác nhận đã hoàn trả
    bằng `refunded: true` ngay trong body `approve`, hoặc sau đó qua `PUT .../mark-refunded` (endpoint
    mới) — mục 6.4/6.5/6.6b/6.7b. Khoản hoàn trả **không có hạn xử lý** (khác hẳn hoá đơn tất toán),
    nên FE cần tự hiển thị nhắc nhở trên UI quản trị thay vì trông chờ hệ thống tự cảnh báo. Đây
    cũng là **breaking change** thêm cho body `approve` (thêm field `refunded`, không bắt buộc nên
    không phá code cũ nếu chỉ đơn giản bỏ qua field mới).
19. **(Cập nhật 2026-09-13 — tiếp)** Thêm `GET /room-transfer-requests/{id}/price-preview` (mục
    6.5b) — cho phép xem trước `priceDifferenceAmount`/`refundAmount` **trước khi BQL duyệt** (lúc
    `status` còn `pending`), vì 2 field này trên `GET /room-transfer-requests/{id}` bình thường chỉ
    có giá trị **sau khi duyệt**. Tính tạm bằng đúng công thức ở điểm 17/18, không lưu, không tạo
    `Bill`. Trả `409` nếu yêu cầu không còn `pending`.
20. **(Cập nhật 2026-09-13 — tiếp)** Thêm `GET /room-transfer-requests/price-preview?desiredRoomId=`
    (mục 6.5c, chỉ phía sinh viên) — xem trước chênh lệch giá **trước cả khi tạo yêu cầu**
    (`POST`), chỉ cần `desiredRoomId` (không cần `desiredBedId`, không cần request `id`). BE tự lấy
    phòng hiện tại từ hồ sơ lưu trú của sinh viên đăng nhập. Dùng chung công thức với điểm 19,
    không lưu, không tạo `Bill`. `400` nếu sinh viên chưa có hồ sơ lưu trú hoặc phòng không tồn tại.
21. **(Cập nhật 2026-09-13 — tiếp)** Đổi công thức tính chênh lệch tiền phòng (mục 6.5, điểm 17) từ
    prorate theo **ngày** sang prorate theo **tháng** (`usedPeriod`/`remainingPeriod` tính bằng
    `ChronoUnit.MONTHS`, không phải `DAYS`) — xem công thức đầy đủ ở `quy-trinh-chuyen-phong.md`
    mục 5. Không đổi field response (`priceDifferenceAmount`/`refundAmount` vẫn cùng kiểu, cùng ý
    nghĩa) — chỉ đổi cách tính bên trong, số tiền ra kết quả sẽ khác bản cũ (dùng tháng nguyên thay
    vì ngày lẻ) và **ổn định trong suốt 1 tháng** thay vì đổi mỗi ngày như trước.

---

## 1. Base URL & Authentication

```text
http://localhost:8080/api/sdms/v1
```

```http
Authorization: Bearer <access_token>
```

API tạo/xem yêu cầu của "tôi" luôn lấy `studentId` từ JWT — **không** nhận `studentId` trong
request body/query. API duyệt (nhân viên) yêu cầu role `ADMIN` hoặc `EMPLOYEE` (hệ thống không có
role `STAFF` riêng).

## 2. Định dạng lỗi & phân trang (dùng chung toàn bộ API bên dưới)

```json
{
  "timestamp": "2026-08-30T09:30:12Z",
  "status": 400,
  "error": "Bad Request",
  "message": "reason: reason không được để trống",
  "path": "/api/sdms/v1/room-transfer-requests"
}
```

- `400` — validate lỗi hoặc vi phạm ràng buộc nghiệp vụ.
- `401/403` — chưa đăng nhập / không đúng vai trò.
- `404` — không tìm thấy bản ghi, hoặc bản ghi không thuộc về người gọi.
- `409` — xung đột trạng thái (tạo trùng khi đã có yêu cầu `pending`, duyệt yêu cầu đã xử lý...).

```ts
type PageResponse<T> = {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
};
```

Toàn bộ ngày giờ (`submittedAt`, `createdAt`, `effectiveDate`...) là ISO-8601 UTC.

---

## 3. Đính kèm (Attachments)

Dùng chung cho mọi loại yêu cầu có ảnh/tài liệu minh chứng.

### Upload

```http
POST /attachments
Content-Type: multipart/form-data

file: <binary>
```

Giới hạn 10MB/file. Response:

```json
{
  "id": "3d2b1a0c-...",
  "name": "IMG_001.jpg",
  "size": "245.3 KB",
  "kind": "image",
  "url": "/files/3d2b1a0c-....jpg",
  "contentType": "image/jpeg"
}
```

- `kind`: `"image"` nếu `contentType` bắt đầu bằng `image/`, ngược lại `"document"`.
- `url`: đường dẫn **tương đối**, nối trực tiếp vào `BASE_URL` (đã có `/api/sdms/v1`) để ra URL
  đầy đủ, ví dụ `${BASE_URL}${url}` = `http://localhost:8080/api/sdms/v1/files/3d2b1a0c-....jpg`.
  Endpoint `GET {BASE_URL}/files/**` **public, không cần Bearer token**.

### Dùng trong các form khác

Gọi `POST /attachments` trước, lấy `id` trả về, đưa vào mảng `attachmentIds` khi tạo yêu cầu. Các
response của yêu cầu (chuyển phòng, trả phòng, hỗ trợ & bảo trì) sẽ trả lại mảng `attachments` đầy
đủ metadata:

```ts
type AttachmentSummary = {
  id: string;
  name: string;
  size: string;
  kind: 'document' | 'image';
  url: string;
};
```

---

## 4. Luồng 1: Đăng ký KTX (Registration)

### 4.1 Data model

```ts
type RegistrationStatus =
  | 'pending_payment' // đã chọn phòng/giường, chưa thanh toán
  | 'paid'            // trạng thái trung gian, không còn tồn tại lâu — pay() tự chuyển thẳng sang approved
  | 'approved'        // pay() thành công — giường chuyển occupied, sinh hồ sơ lưu trú + biên bản nhận phòng
  | 'rejected'
  | 'cancelled'       // sinh viên tự huỷ khi chưa thanh toán
  | 'expired';        // quá hạn thanh toán (paymentDeadline), tự động khi GET/pay lần kế tiếp

type Registration = {
  id: string;
  studentId: string;
  buildingId: string;
  buildingName: string;
  floorId: string;
  floorName: string;
  roomId: string;
  roomCode: string;
  bedId: string;
  bedCode: string;
  pricingPeriod: '6months' | '1year';
  totalAmount: number; // room.price * (6 hoặc 12 tháng)
  status: RegistrationStatus;
  paymentDeadline: string | null; // mặc định 72h sau khi tạo
  processedNote: string | null;
  processedBy: string | null; // username nhân viên đã duyệt/từ chối
  processedAt: string | null;
  createdAt: string;
  updatedAt: string;
};
```

Buildings/Floors/Rooms/Beds vẫn dùng nguyên API Facilities đã có (`GET /buildings`,
`GET /floors?buildingId=`, `GET /rooms?buildingId=&floorId=`) để lấy dữ liệu chọn bước 1–4.

### 4.2 API

**Phía sinh viên:**

| Method | Path | Mô tả |
|---|---|---|
| POST | `/registrations` | Tạo đăng ký mới |
| GET | `/registrations/me` | Đăng ký gần nhất của tôi (404 nếu chưa từng đăng ký) |
| POST | `/registrations/{id}/pay` | Xác nhận thanh toán ngay → tự hoàn tất → `approved` (không qua duyệt) |
| POST | `/registrations/{id}/cancel` | Tự huỷ (chỉ khi `pending_payment`, tức trước khi gọi `pay`) → nhả giường |
| GET | `/registrations/{id}` | Chi tiết 1 đăng ký (chủ sở hữu hoặc nhân viên) |

**Phía nhân viên** (role `ADMIN`/`EMPLOYEE`):

| Method | Path | Mô tả |
|---|---|---|
| GET | `/registrations?page=&size=&status=` | Danh sách toàn hệ thống |
| PUT | `/registrations/{id}/approve` | Duyệt (chỉ khi `paid`) — body `{ "note": "..." }` |
| PUT | `/registrations/{id}/reject` | Từ chối (khi `pending_payment`/`paid`) — body `{ "note": "..." }` |

Request `POST /registrations`:

```json
{
  "buildingId": "b1e2c3d4-...",
  "floorId": "f1e2c3d4-...",
  "roomId": "r1e2c3d4-...",
  "bedId": "bed-07",
  "pricingPeriod": "6months"
}
```

### 4.3 Ràng buộc đã hiện thực

- Mỗi sinh viên chỉ có **tối đa 1 đăng ký đang hoạt động** (`pending_payment`/`paid`/`approved`) —
  tạo mới khi đã có sẽ trả `409`.
- Giường được giữ chỗ (`bed.status = reserved`, `bed.studentId` được gán) ngay khi tạo, chuyển
  `occupied` khi `approve`, trả về `available` khi `reject`/`cancel`/hết hạn thanh toán.
- `GET /registrations/me` và `POST /registrations/{id}/pay` tự kiểm tra `paymentDeadline`: nếu đã
  quá hạn mà vẫn `pending_payment`, tự chuyển `expired` và nhả giường (không cần cron job).
- `pay` tự hoàn tất toàn bộ phần việc trước đây thuộc về `approve`, không cần nhân viên can thiệp:
  - chuyển giường sang `occupied`;
  - cập nhật `Student.roomNumber`/`Student.status = active`;
  - tạo 1 `ResidencyRecord` loại `new` (mục 10);
  - tạo sẵn 1 biên bản **Nhận phòng** (`CheckInRecord`, trạng thái `pending`) với danh sách tài sản
    lấy từ module Facilities Assets theo phòng vừa thanh toán.
  - response của `pay` trả về `status: "approved"` ngay lập tức — FE điều hướng sinh viên sang
    `/student/check-in`, tại đó `GET /check-in/me` sẽ thấy ngay biên bản vừa tạo.
- `PUT /registrations/{id}/approve|reject` (nhân viên) vẫn còn tồn tại nhưng chỉ dùng cho các bản
  ghi ngoại lệ đang kẹt ở `paid` (ví dụ dữ liệu cũ) — không còn là bước bắt buộc trong luồng chuẩn.

---

## 5. Luồng 2: Nhận phòng (Check-in)

### 5.1 Data model

```ts
type HandoverAssetStatus = 'unchecked' | 'ok' | 'issue';
type HandoverIssueType = 'damaged' | 'missing' | 'notWorking' | 'abnormal';

type HandoverAsset = {
  id: string; // = assetId trong module Facilities Assets
  name: string;
  category: string; // = Asset.type
  quantity: number; // luôn = 1 (Facilities Assets quản lý theo từng món, không theo số lượng)
  status: HandoverAssetStatus;
  note: string | null;
  issueType: HandoverIssueType | null;
  evidence: AttachmentSummary[];
};

type CheckInStatus = 'pending' | 'completed';

type CheckInRecord = {
  id: string;
  registrationId: string;
  studentId: string;
  roomId: string;
  roomCode: string;
  bedId: string;
  bedCode: string;
  building: string; // tên toà
  floor: string; // tên tầng
  roomType: string | null;
  expectedCheckInDate: string; // yyyy-MM-dd
  actualCheckInDate: string | null; // set khi submit
  stayStartDate: string; // yyyy-MM-dd
  status: CheckInStatus;
  assets: HandoverAsset[];
  initialElectricity: number | null;
  initialWater: number | null;
  depositPaid: number | null;
  hasSignature: boolean;
  lockedAt: string | null; // != null nghĩa là biên bản đã khoá, không sửa được nữa
};
```

> `initialElectricity`/`initialWater`/`depositPaid` hiện chưa có API riêng để nhân viên ghi nhận —
> BE để sẵn 3 trường này trên `CheckInRecord` (mặc định `null`) cho một tác vụ sau, chưa nằm trong
> phạm vi 5 luồng tự phục vụ này.

### 5.2 API

| Method | Path | Mô tả |
|---|---|---|
| GET | `/check-in/me` | Biên bản nhận phòng đang `pending` của tôi (404 nếu không có) |
| PUT | `/check-in/{id}/assets/{assetId}` | Đánh giá 1 tài sản (`ok` hoặc `issue` + mô tả + ảnh) |
| POST | `/check-in/{id}/submit` | Xác nhận nhận phòng — khoá biên bản, tự sinh yêu cầu bảo trì |
| POST | `/check-in/{id}/room-transfer-request` | Gửi yêu cầu chuyển phòng ngay khi có sự cố (mục 5.4) |

Request `PUT /check-in/{id}/assets/{assetId}` (đánh dấu OK):

```json
{ "status": "ok" }
```

Đánh dấu có sự cố:

```json
{
  "status": "issue",
  "issueType": "damaged",
  "note": "Cửa tủ quần áo bị kẹt",
  "evidenceAttachmentIds": ["3d2b1a0c-..."]
}
```

Request `POST /check-in/{id}/submit`:

```json
{ "hasSignature": true }
```

Response — trả `400` nếu còn tài sản `unchecked` hoặc `hasSignature` không phải `true`:

```json
{
  "completedAt": "2026-09-05T02:00:00Z",
  "maintenanceRequests": [
    {
      "id": "YCBT-CI-5D4C3B2A",
      "assetId": "AST-04",
      "assetName": "Máy lạnh",
      "source": "check_in",
      "status": "pending",
      "description": "Máy lạnh không hoạt động"
    }
  ]
}
```

### 5.3 Sự cố tài sản → tự sinh yêu cầu Hỗ trợ & bảo trì

Mỗi tài sản `status: "issue"` khi `submit` tự sinh 1 `SupportMaintenanceRequest` với
`source: "check_in"`, `originCheckInAssetId` = id tài sản — xuất hiện ngay trong
`GET /support-maintenance-requests/me` của sinh viên và hàng đợi duyệt của nhân viên, dùng chung
100% API với mục 8.

### 5.4 Sự cố tài sản → gửi ngay Yêu cầu chuyển phòng

Nếu biên bản có **≥ 1** tài sản `issue` (không cần đợi khoá biên bản):

```http
POST /check-in/{id}/room-transfer-request
```

```json
{
  "desiredBuildingId": "b2...",
  "desiredFloorId": "f2...",
  "desiredRoomId": "r2...",
  "desiredBedId": "bed-02",
  "reason": "Phòng có nhiều thiết bị hư hỏng, ảnh hưởng sinh hoạt."
}
```

Trả về `RoomTransferRequest` bình thường (cấu trúc như mục 6.1) với `id` mang tiền tố
`YCCP-CI-...` và `originCheckInId` = id biên bản. Mỗi biên bản chỉ tạo được **tối đa 1** yêu cầu
theo cách này (`409` nếu gọi lại lần 2); vẫn tính vào giới hạn "tối đa 1 yêu cầu chuyển phòng đang
`pending`" chung của sinh viên (mục 6.3).

> **(Cập nhật 2026-09-12)** Sau khi tạo yêu cầu chuyển phòng theo cách này, biên bản nhận phòng bị
> **khoá ngay** (`lockedAt` được set) — sinh viên **không thể** gọi tiếp `PUT
> /check-in/{id}/assets/{assetId}` hoặc `POST /check-in/{id}/submit` trên biên bản đó nữa (trả
> `409 "Biên bản nhận phòng đã được khoá"`). Nói cách khác, với mỗi tài sản báo sự cố, sinh viên chỉ
> chọn **1 trong 2**: (a) chuyển phòng — không sinh yêu cầu hỗ trợ & bảo trì; hoặc (b) nhận phòng
> (`submit`) — tự sinh 1 `SupportMaintenanceRequest` gửi ngay cho nhân viên (mục 5.3). Yêu cầu hỗ
> trợ & bảo trì **chỉ** được gửi cho admin tại thời điểm `submit`, không phải khi đánh dấu `issue`.

---

## 6. Luồng 3: Yêu cầu chuyển phòng (Room Transfer Request)

> **(Cập nhật 2026-09-12)** Bổ sung toàn bộ mục 6.4-6.7: kiểm tra tài sản phòng cũ khi duyệt, tất
> toán chênh lệch giá/đền bù trước khi hoàn tất, hạn thanh toán 3 ngày. Xem thêm
> `quy-trinh-chuyen-phong.md` ở repo root để hiểu đầy đủ nghiệp vụ. **Không có tiền cọc** trong toàn
> bộ luồng này.

### 6.1 Data model

```ts
type RoomTransferStatus = 'pending' | 'awaiting_settlement' | 'approved' | 'rejected' | 'expired';

type RoomTransferLocation = {
  buildingId: string | null;
  building: string | null;
  floorId: string | null;
  floor: string | null;
  roomId: string | null;
  room: string | null;
  bedId: string | null;
  bed: string | null;
};

type RequestTimelineItem = {
  status: 'submitted' | 'awaiting_approval' | 'awaiting_settlement' | 'approved' | 'rejected' | 'expired';
  occurredAt: string;
  actor: string | null; // username nhân viên xử lý, hoặc "system" khi tự hết hạn
};

type HandoverAssetStatus = 'ok' | 'issue';
type HandoverIssueType = 'damaged' | 'missing' | 'notWorking' | 'abnormal';
type CostResponsibility = 'student' | 'dormitory' | 'none';

type RoomTransferAssetEvaluation = {
  assetId: string;
  assetCode: string;
  assetName: string;
  status: HandoverAssetStatus;
  issueType: HandoverIssueType | null;
  note: string | null;
  evidence: AttachmentSummary[];
  costAmount: number | null;
  costResponsibility: CostResponsibility | null;
};

type RoomTransferRequest = {
  id: string;
  studentId: string;
  studentCode: string;
  studentName: string;
  faculty: string | null;
  className: string | null; // = Student.course
  phone: string | null;
  email: string | null;
  submittedAt: string;
  status: RoomTransferStatus;
  currentLocation: RoomTransferLocation; // BE tự tra từ hồ sơ lưu trú hiện tại
  desiredLocation: RoomTransferLocation;
  reason: string;
  attachments: AttachmentSummary[];
  processedNote: string | null;
  processedBy: string | null;
  processedAt: string | null;
  originCheckInId: string | null; // có giá trị nếu tạo từ mục 5.4
  // Kiểm tra tài sản + tất toán — chỉ có giá trị sau khi BQL duyệt (mục 6.4-6.6)
  assetInspectionCompletedAt: string | null;
  assetEvaluations: RoomTransferAssetEvaluation[]; // rỗng khi còn "pending"
  priceDifferenceAmount: number | null; // chênh lệch tiền phòng phải thu thêm (đã prorate)
  compensationAmount: number | null; // tổng đền bù tài sản mà sinh viên phải chịu
  settlementRequired: boolean; // true nếu có hoá đơn tất toán cần thanh toán trước khi hoàn tất
  settlementDueAt: string | null; // hạn thanh toán = thời điểm duyệt + 3 ngày
  settlementBills: Bill[]; // hoá đơn tất toán sinh ra từ yêu cầu này (billType: "roomTransferSettlement")
  // Hoàn trả — có giá trị khi phòng mới RẺ HƠN phòng cũ (mục 6.5). Không có hạn xử lý.
  refundAmount: number | null; // số tiền KTX phải hoàn trả lại cho sinh viên
  refundConfirmed: boolean; // BQL đã xác nhận hoàn trả xong chưa
  refundConfirmedBy: string | null;
  refundConfirmedAt: string | null;
  settledAt: string | null; // thời điểm tất toán xong + đổi giường thật
  expiredAt: string | null; // thời điểm hệ thống tự đánh dấu hết hạn tất toán
  forcedCompletionNote: string | null; // lý do BQL xác nhận hoàn tất ngoài quy trình (mục 6.7)
  forcedCompletionBy: string | null;
  forcedCompletionAt: string | null;
  history: RequestTimelineItem[];
};
```

### 6.2 API — phía sinh viên

| Method | Path | Mô tả |
|---|---|---|
| POST | `/room-transfer-requests` | Tạo yêu cầu mới |
| GET | `/room-transfer-requests/me?page=&size=` | Danh sách của tôi |
| GET | `/room-transfer-requests/{id}` | Chi tiết |
| GET | `/room-transfer-requests/{id}/price-preview` | Xem trước chênh lệch giá khi còn `pending` (mục 6.5b) |
| GET | `/room-transfer-requests/price-preview?desiredRoomId=` | Xem trước chênh lệch giá **trước khi tạo yêu cầu** (mục 6.5c) |
| POST | `/bills/{id}/payment` | Thanh toán hoá đơn tất toán (dùng chung API hoá đơn, mục 9.1) |

Request body tạo yêu cầu:

```json
{
  "desiredBuildingId": "b2e2c3d4-...",
  "desiredFloorId": "f2e2c3d4-...",
  "desiredRoomId": "r2e2c3d4-...",
  "desiredBedId": "bed-02",
  "reason": "Phòng hiện tại bị ồn vào ban đêm.",
  "attachmentIds": ["3d2b1a0c-..."]
}
```

`desiredFloorId` là tuỳ chọn (có thể bỏ trống nếu FE không bắt chọn tầng riêng). `reason` bắt buộc,
tối đa 500 ký tự.

Sau khi thanh toán **hết** các hoá đơn trong `settlementBills` (`POST /bills/{id}/payment`), BE tự
động hoàn tất chuyển phòng ngay trong response đó — FE nên gọi lại `GET /room-transfer-requests/{id}`
sau khi thanh toán hoá đơn cuối cùng để lấy `status: "approved"` mới nhất, hoặc dựa vào
`settlementBills` trong response `GET` để tự tính "còn thiếu bao nhiêu hoá đơn".

### 6.3 API — phía nhân viên (role `ADMIN`/`EMPLOYEE`)

| Method | Path | Mô tả |
|---|---|---|
| GET | `/room-transfer-requests?page=&size=&keyword=&status=&currentBuilding=&desiredBuilding=&fromDate=&toDate=` | Danh sách + lọc (`fromDate`/`toDate` dạng `yyyy-MM-dd`) |
| GET | `/room-transfer-requests/{id}/price-preview` | Xem trước chênh lệch giá khi còn `pending` (mục 6.5b) |
| GET | `/room-transfer-requests/{id}/asset-checklist` | Danh sách tài sản phòng cũ cần kiểm tra trước khi duyệt (mục 6.4) |
| PUT | `/room-transfer-requests/{id}/approve` | Duyệt — kèm luôn kết quả kiểm tra tài sản (mục 6.4) |
| PUT | `/room-transfer-requests/{id}/reject` | Từ chối — body `{ "note": "..." }` |
| PUT | `/room-transfer-requests/{id}/force-complete` | Xác nhận hoàn tất ngoài quy trình (mục 6.7) |
| PUT | `/room-transfer-requests/{id}/mark-refunded` | Xác nhận đã hoàn trả tiền thừa cho sinh viên (mục 6.5) |

### 6.4 Duyệt kèm kiểm tra tài sản

BQL gọi `GET /room-transfer-requests/{id}/asset-checklist` để lấy danh sách tài sản của **phòng
cũ** (dùng chung `AssetResponse` của module Facilities Assets), hiển thị form tick từng món. Tài sản
nào không tick "hư hao" thì **không cần gửi lên** — mặc định BE coi là `"ok"`.

```http
PUT /room-transfer-requests/{id}/approve
```
```json
{
  "note": "Đã kiểm tra, đồng ý cho chuyển phòng",
  "assetEvaluations": [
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

- `status`: `"ok"` hoặc `"issue"`. `issueType` bắt buộc khi `"issue"`.
- `costResponsibility`: `"student"` / `"dormitory"` / `"none"` — chỉ `"student"` với `costAmount > 0`
  mới cộng vào hoá đơn đền bù. Bỏ trống = `"none"` (ghi nhận hư hao nhưng không thu tiền).
- `note`/`assetEvaluations` đều tuỳ chọn — bỏ trống `assetEvaluations` (hoặc `[]`) nghĩa là toàn bộ
  tài sản phòng cũ đều `"ok"`.
- `refunded` (**mới, 2026-09-13**): chỉ có ý nghĩa khi phòng mới **rẻ hơn** phòng cũ (BE tự tính ra
  `refundAmount` — mục 6.5). Gửi `true` nếu BQL đã chuẩn bị sẵn và hoàn trả tiền thừa cho sinh viên
  ngay lúc bấm duyệt; bỏ trống/`false` nếu chưa — có thể xác nhận sau qua mục 6.7b.

### 6.5 Kết quả sau khi duyệt — chênh lệch giá 2 chiều

Hệ thống luôn tự tính chênh lệch giá phòng cũ/mới (đã prorate theo số **tháng** còn lại của kỳ ở đã
đóng — xem `quy-trinh-chuyen-phong.md` mục 5) ngay khi BQL bấm duyệt, phân theo 3 trường hợp:

- **Phòng mới đắt hơn** → `priceDifferenceAmount` có giá trị, sinh 1 hoá đơn trong `settlementBills`
  (`billType: "roomTransferSettlement"`) — sinh viên phải nộp thêm (mục 6.6).
- **Phòng mới rẻ hơn** → `refundAmount` có giá trị (số dương), **không** sinh hoá đơn (không có
  "hoá đơn âm") — KTX phải hoàn trả lại cho sinh viên. Trên UI duyệt, khi thấy trường hợp này, hiện
  **nút "Đã hoàn trả tiền thừa"** để BQL tick xác nhận (gửi `refunded: true` trong body `approve`
  nếu tick trước khi bấm duyệt, hoặc dùng mục 6.7b nếu xác nhận sau).
- **Bằng nhau, hoặc thiếu dữ liệu để tính** (sinh viên chưa có `CheckInRecord` hoàn tất) → cả 2
  field đều `null`, không có gì cần xử lý ở bước này.

Cả `priceDifferenceAmount` (nộp thêm) và `refundAmount` (hoàn trả) có thể xuất hiện **đồng thời**
với đền bù tài sản (`compensationAmount`) — 3 khoản này độc lập với nhau, ví dụ phòng mới rẻ hơn
(`refundAmount`) nhưng tài sản phòng cũ lại hư hao (`compensationAmount` vẫn sinh hoá đơn).

**Nếu không có khoản nào trong 3 khoản trên** (hoặc `refundAmount`/hoá đơn đã được xử lý xong ngay
lúc duyệt) → hoàn tất ngay trong response của `approve`: `status: "approved"`, giường đã đổi thật.

**Nếu còn ít nhất 1 khoản chưa xử lý xong** (hoá đơn chưa `paid`, hoặc `refundAmount` chưa
`refundConfirmed`) → `status: "awaiting_settlement"` — **chưa đổi giường**. Giường đích chuyển sang
giữ chỗ (không hiển thị `available` cho sinh viên khác) nhưng phòng cũ của sinh viên chưa được giải
phóng. `settlementDueAt` (hạn 3 ngày) chỉ được set khi có hoá đơn cần thanh toán — khoản hoàn trả
**không có hạn xử lý** (mục 6.6b).

### 6.5b Xem trước chênh lệch giá (khi còn `pending`) — (mới, 2026-09-13)

Toàn bộ mục 6.5 chỉ tính ra `priceDifferenceAmount`/`refundAmount` **lúc BQL duyệt** — trước đó,
khi yêu cầu còn `pending`, 2 field này luôn `null` trong `GET /room-transfer-requests/{id}` (chưa
có gì để tính/lưu). Nếu FE cần hiển thị số tiền ước tính ngay khi sinh viên vừa tạo yêu cầu (hoặc
BQL xem trước khi duyệt), gọi thêm:

```http
GET /room-transfer-requests/{id}/price-preview
```
```json
{ "priceDifferenceAmount": 150000, "refundAmount": null }
```

- Dùng chung đúng công thức tính ở mục 5 (`quy-trinh-chuyen-phong.md`), nhưng **chỉ tính tạm, không
  lưu vào DB, không tạo Bill** — gọi lại nhiều lần vẫn an toàn.
- Chỉ 1 trong 2 field khác `null` tại một thời điểm (giống response `approve`): có giá trị ở
  `priceDifferenceAmount` nếu phòng mới đắt hơn, ở `refundAmount` nếu phòng mới rẻ hơn, cả 2 `null`
  nếu bằng giá hoặc thiếu dữ liệu để tính (chưa có `CheckInRecord` hoàn tất).
- **`409`** nếu yêu cầu không còn `pending` (đã duyệt/từ chối/hết hạn) — lúc đó số liệu **chính
  thức** đã có sẵn trong `GET /room-transfer-requests/{id}` (`priceDifferenceAmount`/`refundAmount`
  đã lưu), không cần gọi preview nữa.
- **Lưu ý cho FE**: số tiền preview là **ước tính tại thời điểm gọi**, có thể khác con số cuối cùng
  lúc duyệt nếu số tháng đã ở (`usedPeriod`) tăng thêm giữa lúc xem trước và lúc duyệt — vì tính
  theo **tháng** (mục 5), số này ổn định suốt 1 tháng, chỉ đổi khi qua mốc tháng mới, không đổi mỗi
  ngày như trước — không dùng số này để hiển thị như số tiền cuối cùng, chỉ nên ghi rõ là "ước tính,
  có thể thay đổi tới lúc BQL duyệt".

### 6.5c Xem trước chênh lệch giá — TRƯỚC KHI tạo yêu cầu — (mới, 2026-09-13)

Mục 6.5b vẫn cần đã tạo yêu cầu (`POST`) rồi mới xem trước được. Nếu FE muốn hiển thị ước tính ngay
lúc sinh viên **đang chọn phòng đích** (chưa bấm "Gửi yêu cầu"), gọi:

```http
GET /room-transfer-requests/price-preview?desiredRoomId=r2e2c3d4-...
```
```json
{ "priceDifferenceAmount": null, "refundAmount": 80000 }
```

- Chỉ cần `desiredRoomId` — **không cần** `desiredBedId` (giá tính theo `Room.price`, không phụ
  thuộc giường cụ thể) và không cần tạo request trước.
- BE tự lấy phòng hiện tại từ hồ sơ lưu trú đang hiệu lực của sinh viên đăng nhập — FE không truyền
  `currentRoomId`.
- Cùng công thức, cùng quy tắc `null`/giá trị, và cùng lưu ý "chỉ là ước tính" như mục 6.5b.
- **`400`** nếu sinh viên chưa có hồ sơ lưu trú hiện tại, hoặc `desiredRoomId` không tồn tại.
- Endpoint này và mục 6.5b **độc lập, không thay thế nhau**: 6.5c dùng lúc chọn phòng (chưa có
  request), 6.5b dùng sau khi đã tạo request nhưng còn `pending` (ví dụ trang chi tiết yêu cầu vừa
  gửi).

### 6.6 Sinh viên nộp thêm — hết hạn tất toán

Nếu quá `settlementDueAt` (mặc định 3 ngày) mà `settlementBills` vẫn còn hoá đơn chưa `paid`, lần
gọi `GET` tiếp theo (của sinh viên hoặc nhân viên) sẽ tự chuyển `status: "expired"` — **không phải
cron chạy nền**, chỉ cập nhật khi có ai đọc lại yêu cầu đó. Khi `expired`: phòng cũ giữ nguyên,
không đổi giường; hoá đơn tất toán vẫn còn đó (sinh viên vẫn có thể thanh toán trễ để xem như hoàn
tất — chưa hỗ trợ trong bản này, coi `expired` là chấm dứt yêu cầu).

### 6.6b KTX hoàn trả — không có hạn xử lý

Khác với hoá đơn (mục 6.6), khoản `refundAmount` **không bao giờ tự `expired`** — vì tiền là KTX nợ
sinh viên, không hợp lý để hệ thống "phạt" sinh viên chỉ vì BQL chưa kịp hoàn tiền. Yêu cầu treo ở
`awaiting_settlement` cho tới khi BQL chủ động xác nhận qua 1 trong 2 cách ở mục 6.4/6.7b. FE nên
hiển thị rõ ràng khoản này trên UI quản trị (ví dụ badge đỏ "Còn nợ hoàn trả X đồng") để BQL không
quên xử lý, vì hệ thống không có cơ chế nhắc nhở tự động.

### 6.7 Xác nhận hoàn tất ngoài quy trình

Khi thực tế cần cho sinh viên chuyển ngay dù chưa tất toán (phòng cũ hỏng, cần giải phóng gấp...),
BQL gọi:

```http
PUT /room-transfer-requests/{id}/force-complete
{ "reason": "Phòng cũ hỏng hệ thống điện, cần di dời gấp trước khi tất toán xong" }
```

Chỉ dùng được khi `status` đang `awaiting_settlement` hoặc `expired`. `reason` bắt buộc. Sau khi gọi:
đổi giường thật ngay, `status: "approved"`, `forcedCompletionNote/By/At` được điền. Hoá đơn tất toán
chưa thanh toán **không bị huỷ** — vẫn nằm trong danh sách nợ của sinh viên và tự động được tính vào
lần trả phòng cuối kỳ (mục 9.4). Khoản `refundAmount` chưa xác nhận (nếu có) cũng **không bị xoá** —
chỉ còn nằm im trên bản ghi đó, không có cơ chế nhắc nhở tự động (mục 6.6b).

### 6.7b Xác nhận hoàn trả sau (nếu chưa tick lúc duyệt)

```http
PUT /room-transfer-requests/{id}/mark-refunded
{ "note": "Đã chuyển khoản hoàn trả cho sinh viên" }
```

Chỉ dùng được khi `status` đang `awaiting_settlement` và `refundAmount` chưa `refundConfirmed`
(`409` nếu không có khoản hoàn trả nào, hoặc đã xác nhận trước đó). `note` tuỳ chọn. Sau khi gọi:
`refundConfirmed: true`, `refundConfirmedBy/At` được điền — **nếu đây là điều kiện tài chính cuối
cùng còn thiếu** (không còn hoá đơn nào chưa `paid`), BE hoàn tất chuyển phòng ngay trong cùng
response (`status: "approved"`, đổi giường thật) — không cần gọi thêm API nào khác.

### 6.8 Ràng buộc đã hiện thực

- Tối đa **1 yêu cầu `pending`** và **1 yêu cầu `awaiting_settlement`** tại một thời điểm/sinh viên
  → `409` nếu vi phạm (tạo yêu cầu mới trong lúc còn yêu cầu chờ tất toán cũng bị chặn).
- Tạo mới yêu cầu **400** nếu giường mong muốn không còn `available`, hoặc sinh viên chưa có hồ sơ
  lưu trú hiện tại (chưa từng nhận phòng).
- `approve` **409** nếu yêu cầu không còn `pending`, hoặc giường mong muốn vừa hết `available`
  (race-condition 2 yêu cầu cùng chọn 1 giường).
- `reject` chỉ đổi `status`, không tác động giường/hồ sơ lưu trú/tài sản.
- Mỗi tài sản `"issue"` khi duyệt được ghi 1 dòng lịch sử bảo trì trong module Facilities Assets
  (asset chuyển `condition = maintenance`) — dùng chung cơ chế với mục 8.4.

---

## 7. Luồng 4: Yêu cầu trả phòng (Room Checkout Request)

### 7.1 Data model

```ts
type RoomCheckoutStatus = 'pending' | 'approved' | 'rejected';

type RoomCheckoutRequest = {
  id: string;
  studentId: string;
  studentCode: string;
  studentName: string;
  faculty: string | null;
  className: string | null;
  phone: string | null;
  email: string | null;
  building: string; // tên toà — BE tự tra từ hồ sơ lưu trú hiện tại
  floor: string | null;
  room: string; // mã phòng
  bed: string; // mã giường
  submittedAt: string;
  expectedCheckoutDate: string; // yyyy-MM-dd
  status: RoomCheckoutStatus;
  reason: string;
  studentNote: string | null;
  attachments: AttachmentSummary[];
  processedNote: string | null;
  processedBy: string | null;
  processedAt: string | null;
  // Quyết toán — chỉ có giá trị SAU KHI approve (null khi còn pending/rejected). Xem mục 9.
  depositAmount: number | null; // tiền cọc lấy từ biên bản nhận phòng gần nhất đã COMPLETED
  totalIncurredCost: number | null; // tổng mọi Bill của sinh viên (trừ bill đã cancelled)
  totalPaidCost: number | null; // tổng Bill đã status = "paid" (không bị trừ lại vào công nợ)
  outstandingDebt: number | null; // tổng Bill còn "pending"/"failed" tại thời điểm duyệt
  depositRefundAmount: number | null; // = max(0, depositAmount - outstandingDebt)
  remainingDebtAfterDeposit: number | null; // = max(0, outstandingDebt - depositAmount)
  settledAt: string | null;
  bills: Bill[]; // toàn bộ hoá đơn của sinh viên (mục 9.1) — hiển thị bảng chi tiết quyết toán
  history: RequestTimelineItem[];
};
```

### 7.2 API

**Phía sinh viên:**

| Method | Path | Mô tả |
|---|---|---|
| POST | `/room-checkout-requests` | Tạo yêu cầu trả phòng |
| GET | `/room-checkout-requests/me?page=&size=` | Danh sách của tôi |
| GET | `/room-checkout-requests/{id}` | Chi tiết |

```json
{
  "expectedCheckoutDate": "2026-12-15",
  "reason": "Kết thúc khoá học.",
  "studentNote": "",
  "attachmentIds": []
}
```

**Phía nhân viên:**

| Method | Path | Mô tả |
|---|---|---|
| GET | `/room-checkout-requests?page=&size=&keyword=&status=&building=&room=` | Danh sách + lọc |
| PUT | `/room-checkout-requests/{id}/approve` | Duyệt — **tự quyết toán** (xem body/response bên dưới) |
| PUT | `/room-checkout-requests/{id}/reject` | Từ chối — body `{ "note": "..." }` |

Request `PUT /room-checkout-requests/{id}/approve` — `extraCharges` dùng khi BQL phát hiện tài sản
hư hỏng/mất mát **chưa từng được ghi nhận** qua yêu cầu hỗ trợ & bảo trì nào, cần tính vào quyết
toán trả phòng ngay lúc duyệt:

```json
{
  "note": "Đã kiểm tra phòng, phát hiện thêm hư hỏng chưa báo cáo.",
  "extraCharges": [
    { "title": "Vỡ kính cửa sổ", "relatedAsset": "Cửa sổ phòng 205", "amount": 350000, "note": "" }
  ]
}
```

`extraCharges` là tuỳ chọn (bỏ trống hoặc `[]` nếu không phát sinh gì thêm). Mỗi phần tử tự sinh 1
`Bill` mới (`billType: "checkoutSettlement"`, `status: "pending"`) **trước khi** BE tính quyết toán,
nên số tiền này được cộng ngay vào `outstandingDebt` của response trả về.

### 7.3 Ràng buộc đã hiện thực

- Tối đa **1 yêu cầu `pending`**/sinh viên → `409` nếu vi phạm; `400` nếu sinh viên chưa có hồ sơ
  lưu trú hiện tại.
- `approve` **tự động hoàn tất việc trả phòng** (không phải chỉ bước "xin phép"): giường →
  `available`, `Student.roomNumber = null`, `Student.status = inactive`,
  `Student.endDate = expectedCheckoutDate`, tạo `ResidencyRecord` loại `checkout` (mục 10). Nhân
  viên không cần thao tác gì thêm ở nơi khác sau khi bấm duyệt.
- **Quyết toán chạy tự động trong `approve`** (mục 9.4): đối chiếu toàn bộ `Bill` của sinh viên
  (không riêng gì bill sinh từ chính yêu cầu trả phòng này — gồm cả bill chi phí sửa chữa từ mục 8
  chưa thanh toán) với tiền cọc lấy từ biên bản nhận phòng. Các khoản **đã `paid` trước đó không bị
  cộng lại** vào `outstandingDebt`/trừ vào cọc.

---

## 8. Luồng 5: Yêu cầu hỗ trợ & bảo trì (Support & Maintenance Request)

> **Cập nhật 2026-09-10:** luồng trạng thái đổi hẳn để khớp nghiệp vụ "sự cố → sửa chữa → chi phí
> phát sinh → thanh toán → xác nhận" — xem điểm 13, mục 0 và mục 9 (Bill).

> **Cập nhật 2026-09-19 — Badge "Báo cáo khi nhận phòng" & miễn phí cho sinh viên:**
> - Yêu cầu có `source: "check_in"` (tự sinh khi sinh viên đánh dấu tài sản `issue` lúc `submit`
>   nhận phòng — xem mục 5.3) **luôn có sẵn 2 field `source`/`originCheckInAssetId`** trong response
>   chi tiết (`GET /support-maintenance-requests/{id}`) — **không cần thêm field mới**. FE chỉ cần
>   check `source === 'check_in'` để hiển thị badge kiểu "Sự cố khi nhận phòng" trong modal chi tiết
>   cho admin (gợi ý: đặt cạnh `title`/`status`, có thể thêm tooltip "Sinh viên không chịu phí sửa
>   chữa cho báo cáo này").
> - **BE đã chặn việc tính phí sinh viên cho loại báo cáo này**: nếu nhân viên gọi
>   `PUT /support-maintenance-requests/{id}/repair` với `costResponsibility: "student"` trên 1 yêu
>   cầu có `source: "check_in"`, API trả **`400`** kèm message
>   `"Đây là báo cáo sự cố khi nhận phòng, sinh viên không có trách nhiệm trả chi phí sửa chữa"` —
>   **không tạo `Bill`**, không đổi trạng thái yêu cầu. FE nên chặn sớm ở UI (ẩn/disable lựa chọn
>   `"student"` trong dropdown `costResponsibility` khi `request.source === 'check_in'`) để tránh
>   nhân viên bấm phải rồi nhận lỗi 400, nhưng **vẫn phải xử lý lỗi 400 này** vì đây là validate ở
>   BE (nguồn lỗi khác với bảng lỗi chung ở mục 0/đầu tài liệu).

### 8.1 Data model

```ts
type SupportMaintenanceStatus =
  | 'pending'    // Chưa tiếp nhận
  | 'received'   // Đã tiếp nhận — BQL đang xử lý
  | 'repaired'   // Đã sửa chữa — chờ sinh viên xác nhận
  | 'completed'  // Hoàn tất (sinh viên xác nhận "đã xong", hoặc auto-confirm sau N ngày)
  | 'reopened'   // Sinh viên phản hồi "chưa xong" — BQL cần xử lý lại
  | 'rejected';  // BQL từ chối (chỉ từ 'pending')
type SupportMaintenancePriority = 'low' | 'medium' | 'high';
type SupportMaintenanceIssueType =
  | 'electrical' | 'plumbing' | 'internet' | 'doorLock' | 'appliance' | 'other';
type SupportMaintenanceSource = 'student_submitted' | 'check_in';
type CostResponsibility = 'student' | 'dormitory' | 'none';

type StudentFeedbackHistoryItem = {
  result: 'done' | 'not_done';
  note: string | null;
  attachments: AttachmentSummary[];
  occurredAt: string;
};

type SupportMaintenanceRequest = {
  id: string;
  studentId: string;
  studentCode: string;
  studentName: string;
  faculty: string | null;
  className: string | null;
  phone: string | null;
  email: string | null;
  title: string;
  description: string;
  issueType: SupportMaintenanceIssueType;
  issueLocation: 'room' | 'commonArea';
  priority: SupportMaintenancePriority;
  status: SupportMaintenanceStatus;
  building: string | null; // BE tự tra từ hồ sơ lưu trú hiện tại
  room: string | null; // chỉ có giá trị khi issueLocation = 'room'
  submittedAt: string;
  attachments: AttachmentSummary[];
  processedNote: string | null; // ghi chú của hành động BQL gần nhất (receive/reject/repair)
  processedBy: string | null;
  processedAt: string | null;
  source: SupportMaintenanceSource;
  originCheckInAssetId: string | null;
  receivedAt: string | null; // mốc chuyển 'received'
  repairedAt: string | null; // mốc chuyển 'repaired'
  costAmount: number | null; // chi phí sửa chữa, do BQL nhập lúc 'repair'
  costResponsibility: CostResponsibility | null;
  billId: string | null; // có giá trị nếu costResponsibility = 'student' và costAmount > 0
  bill: Bill | null; // hoá đơn đầy đủ (mục 9.1) — dùng field bill.status để biết đã thanh toán chưa
  completedAt: string | null;
  completedBy: string | null; // username sinh viên, hoặc "system" nếu auto-confirm
  studentFeedbackAt: string | null; // mốc LẦN GẦN NHẤT sinh viên xác nhận (cả 'done' lẫn 'not_done')
  studentFeedbackNote: string | null; // lý do LẦN GẦN NHẤT — giữ để tương thích ngược, ưu tiên đọc studentFeedbackHistory
  studentFeedbackAttachments: AttachmentSummary[]; // ảnh LẦN GẦN NHẤT — giữ để tương thích ngược
  studentFeedbackHistory: StudentFeedbackHistoryItem[]; // TOÀN BỘ lịch sử — mỗi lần confirm append 1 phần tử, không ghi đè
  reopenCount: number; // số lần bị mở lại
  history: RequestTimelineItem[]; // status thêm: 'received' | 'repaired' | 'reopened' | 'completed'
};
```

### 8.2 API

**Phía sinh viên:**

| Method | Path | Mô tả |
|---|---|---|
| POST | `/support-maintenance-requests` | Tạo yêu cầu |
| GET | `/support-maintenance-requests/me?page=&size=` | Danh sách của tôi (gồm cả yêu cầu tự sinh từ nhận phòng) |
| GET | `/support-maintenance-requests/{id}` | Chi tiết |
| PUT | `/support-maintenance-requests/{id}/confirm` | Xác nhận kết quả sửa chữa — chỉ khi `status = 'repaired'` |

```json
{
  "issueType": "electrical",
  "issueLocation": "room",
  "priority": "medium",
  "title": "Đèn phòng không hoạt động",
  "description": "Đèn học không sáng dù đã thay bóng.",
  "attachmentIds": []
}
```

Lưu ý: **không** gửi `buildingId`/`roomId` — BE tự tra vị trí từ hồ sơ lưu trú hiện tại của sinh
viên (chỉ set `room` khi `issueLocation = "room"`).

Request `PUT .../confirm` — `note`/`attachmentIds` đều tuỳ chọn cho cả 2 trường hợp (ảnh minh
chứng vẫn upload qua `POST /attachments` trước như mọi luồng khác, xem mục 3):

```json
{ "result": "done", "note": "", "attachmentIds": [] }
```

hoặc khi chưa xong (`status` chuyển `reopened`, BQL sẽ `repair` lại) — nên kèm ảnh minh chứng:

```json
{
  "result": "not_done",
  "note": "Đèn vẫn chưa sáng lại như cũ.",
  "attachmentIds": ["3d2b1a0c-...", "9f8e7d6c-..."]
}
```

`note`/`attachmentIds` gửi lên luôn ghi đè vào `studentFeedbackNote`/`studentFeedbackAttachments`
(không cộng dồn qua các lần `confirm`), bất kể `result` là `done` hay `not_done`.

Nếu sinh viên **không gọi `confirm`** trong `app.support-maintenance.auto-confirm-days` ngày (mặc
định **7**, tính từ `repairedAt`), BE tự chuyển `completed` (`completedBy: "system"`) ngay ở lần
`GET .../me` hoặc `GET .../{id}` tiếp theo — không cần FE tự đếm ngày hay polling riêng, chỉ cần
hiển thị đúng `status`/`completedBy` mỗi lần load lại. Trường hợp này `studentFeedbackNote`/
`studentFeedbackAttachments` giữ nguyên giá trị `null`/`[]` (không có phản hồi nào được gửi).

**Phía nhân viên:**

| Method | Path | Mô tả |
|---|---|---|
| GET | `/support-maintenance-requests?page=&size=&keyword=&status=&priority=&issueType=&buildingId=` | Danh sách + lọc |
| PUT | `/support-maintenance-requests/{id}/receive` | Tiếp nhận — body `{ "note": "..." }`. Chỉ từ `pending` |
| PUT | `/support-maintenance-requests/{id}/reject` | Từ chối — body `{ "note": "..." }`. Chỉ từ `pending` |
| PUT | `/support-maintenance-requests/{id}/repair` | Đánh dấu đã sửa chữa, kèm chi phí (nếu có). Từ `received` hoặc `reopened` |

Request `PUT .../repair` — không phát sinh chi phí (bỏ trống hoặc gửi `costAmount: 0`):

```json
{ "note": "Đã thay bóng đèn mới, hoạt động bình thường." }
```

Phát sinh chi phí **sinh viên chịu** — tự sinh 1 `Bill` (mục 9), `billId` trả về trong response:

```json
{
  "note": "Đèn hỏng do sinh viên tự ý đấu nối sai, đã thay mới.",
  "costAmount": 150000,
  "costResponsibility": "student"
}
```

`costResponsibility` nhận `"student"` (sinh viên chịu → tạo `Bill`), `"dormitory"` (KTX chịu →
không tạo `Bill`, chỉ lưu để thống kê) hoặc `"none"`/bỏ trống (không có chi phí). **Riêng yêu cầu
`source: "check_in"` không được chọn `"student"`** — BE trả `400` (xem khung cập nhật 2026-09-19
đầu mục 8).

### 8.3 Ràng buộc đã hiện thực

- Không giới hạn số lượng yêu cầu `pending` cùng lúc.
- `repair` một yêu cầu có `originCheckInAssetId` (sinh từ nhận phòng): BE tự gọi vào lịch sử bảo
  trì của module Facilities Assets (tương đương `POST /assets/{assetId}/maintenance-history`, có
  kèm `costAmount` làm `cost`), chuyển `condition` tài sản sang `maintenance`. (Trước đây việc này
  chạy ở bước `approve` cũ — nay chuyển đúng sang thời điểm "đã sửa chữa".)
- `confirm` **409** nếu `status != 'repaired'`; `400` nếu `result` khác `"done"`/`"not_done"`.
- `repair` **409** nếu `status` không phải `received`/`reopened`; `receive`/`reject` **409** nếu
  `status != 'pending'`.
- `repair` **400** nếu `costResponsibility: "student"` mà `source: "check_in"` — báo cáo sự cố phát
  hiện lúc nhận phòng thì sinh viên không chịu phí, chỉ được chọn `"dormitory"` hoặc `"none"` (xem
  khung "Cập nhật 2026-09-19" đầu mục 8).
- `priority` hiện chỉ mang tính hiển thị/sắp xếp, chưa có SLA/deadline tự động.
- Endpoint `PUT .../approve` **không còn tồn tại** — FE cần đổi mọi lời gọi cũ sang `.../receive`.
- **Trang danh sách/chi tiết của nhân viên nên hiển thị `bill?.status`** ("Chờ thanh toán"/"Đã
  thanh toán"/"Thanh toán thất bại") ngay trên yêu cầu hỗ trợ & bảo trì — không cần gọi thêm
  `GET /bills/{id}` riêng, field `bill` (mục 8.1) đã trả kèm đầy đủ trong response.
- **`studentFeedbackHistory` là append-only** — mỗi lần sinh viên gọi `confirm` (dù `done` hay
  `not_done`) BE thêm 1 phần tử mới, không xoá/ghi đè phần tử cũ. Với yêu cầu bị `reopened` nhiều
  lần, đây là nơi duy nhất xem lại đầy đủ lý do/ảnh của **từng lần** — 3 field
  `studentFeedbackAt/Note/Attachments` chỉ phản ánh lần gần nhất (giữ lại để không phá vỡ UI đang
  dùng 3 field này, nhưng trang admin nên chuyển sang render `studentFeedbackHistory` để không mất
  dữ liệu khi `reopenCount > 1`).

---

## 9. Bill — chi phí phát sinh & thanh toán

Resource **hoàn toàn mới**, thêm để hiện thực đúng nghiệp vụ "sự cố → sửa chữa → chi phí phát sinh
→ thanh toán → quyết toán trả phòng" do người dùng cung cấp. Dùng chung cho 2 nguồn phát sinh:

- **Chi phí sửa chữa** (`billType: "maintenanceCost"`) — tự sinh khi nhân viên `repair` 1 yêu cầu
  hỗ trợ & bảo trì (mục 8) với `costResponsibility: "student"` và `costAmount > 0`.
- **Quyết toán trả phòng** (`billType: "checkoutSettlement"`) — tự sinh khi nhân viên `approve` 1
  yêu cầu trả phòng (mục 7) kèm `extraCharges` (hư hỏng/mất mát phát hiện lúc kiểm phòng, chưa
  từng được báo cáo qua yêu cầu hỗ trợ & bảo trì nào).

**Không có API tạo Bill thủ công/tự do** — mọi `Bill` đều sinh ra từ 1 trong 2 luồng trên, đúng
theo mô tả nghiệp vụ gốc ("hệ thống tạo Bill", không phải BQL tự nhập tay 1 khoản phí rời).

### 9.1 Data model

```ts
type BillType = 'maintenanceCost' | 'checkoutSettlement';
type BillSourceType = 'supportMaintenanceRequest' | 'roomCheckoutRequest';
type BillStatus = 'pending' | 'paid' | 'failed' | 'cancelled'; // "Chờ thanh toán/Đã thanh toán/Thanh toán thất bại"

type Bill = {
  id: string; // mã hiển thị, dạng BILL-XXXXXXXX
  studentId: string;
  studentCode: string;
  studentName: string;
  billType: BillType;
  sourceType: BillSourceType;
  sourceId: string; // id của SupportMaintenanceRequest hoặc RoomCheckoutRequest tương ứng
  title: string; // nội dung phát sinh
  relatedAsset: string | null; // tài sản liên quan (chỉ có ở checkoutSettlement khi BQL nhập)
  amount: number;
  dueDate: string | null; // thời hạn thanh toán — hiện luôn null (sinh viên thanh toán bất kỳ lúc nào)
  status: BillStatus;
  paymentMethod: string | null;
  paidAt: string | null;
  createdBy: string | null; // username nhân viên tạo (qua repair/approve)
  createdAt: string;
  updatedAt: string;
};
```

### 9.2 API

**Phía sinh viên:**

| Method | Path | Mô tả |
|---|---|---|
| GET | `/bills/me?page=&size=&status=` | Lịch sử tài chính — toàn bộ hoá đơn của tôi |
| GET | `/bills/{id}` | Chi tiết 1 hoá đơn |
| POST | `/bills/{id}/payment` | Thanh toán — chỉ khi `status` là `pending`/`failed` |

Request `POST /bills/{id}/payment`:

```json
{ "paymentMethod": "momo" }
```

**Mô phỏng thanh toán** — giống hệt `POST /registrations/{id}/pay` đã có trong hệ thống: BE
**không** gọi cổng thanh toán thật, xác nhận thành công ngay lập tức, chuyển `status: "paid"` và
set `paidAt`. `paymentMethod` chỉ là nhãn hiển thị do FE gửi lên (`"momo"`, `"vnpay"`, `"cash"`,
...), không được BE xác thực với bên thứ ba nào.

**Phía nhân viên:**

| Method | Path | Mô tả |
|---|---|---|
| GET | `/bills?page=&size=&studentId=&status=&billType=&keyword=` | Danh sách + lọc toàn hệ thống |

### 9.3 Ràng buộc đã hiện thực

- `pay` **404** nếu hoá đơn không thuộc về sinh viên đang đăng nhập; **409** nếu `status` không
  phải `pending`/`failed` (đã `paid`/`cancelled` thì không thanh toán lại được).
- Sinh viên **thanh toán ngay khi Bill xuất hiện trong `GET /bills/me`**, không cần chờ đến lúc trả
  phòng — đúng nghiệp vụ mục 4 của bản mô tả gốc.
- Các khoản đã `paid` **không bị tính lại** vào công nợ lúc quyết toán trả phòng (mục 7.3).

### 9.4 Luồng end-to-end (tham khảo khi dựng UI)

1. Sinh viên báo sự cố: `POST /support-maintenance-requests` → `status: "pending"`.
2. Nhân viên tiếp nhận: `PUT .../{id}/receive` → `status: "received"`.
3. Nhân viên sửa xong, có phát sinh chi phí sinh viên chịu: `PUT .../{id}/repair` với
   `{ costAmount, costResponsibility: "student" }` → `status: "repaired"`, response có `billId`.
4. Sinh viên thấy hoá đơn mới trong `GET /bills/me` (`status: "pending"`), thanh toán bất kỳ lúc
   nào qua `POST /bills/{billId}/pay` → `status: "paid"`.
5. Sinh viên xác nhận kết quả sửa chữa qua `PUT /support-maintenance-requests/{id}/confirm`:
   - `{ result: "done" }` → `status: "completed"`.
   - `{ result: "not_done", note }` → `status: "reopened"`, quay lại bước 3 (nhân viên `repair`
     lại, không cần `receive` lại).
   - Không phản hồi sau 7 ngày → BE tự `completed` ở lần load tiếp theo.
6. Lúc trả phòng, nhân viên duyệt `PUT /room-checkout-requests/{id}/approve` (kèm `extraCharges`
   nếu phát hiện hư hỏng mới) → response trả kèm `depositAmount`, `outstandingDebt` (đã gồm mọi
   `Bill` `pending`/`failed` của sinh viên, kể cả bill từ bước 3 nếu **chưa thanh toán**),
   `depositRefundAmount`, `remainingDebtAfterDeposit`.

---

## 10. Hồ sơ lưu trú (Residency Records) — resource mới

Trước đây backend **chưa có** resource này; được thêm mới để đồng bộ dữ liệu giữa 5 luồng tự phục
vụ và trang quản trị "Hồ sơ lưu trú" (nếu FE có trang tương ứng).

```ts
type ResidencyRecordType = 'new' | 'room_transfer' | 'checkout';

type ResidencyRecord = {
  id: string; // UUID nội bộ
  code: string; // mã hồ sơ lưu trú hiển thị, dạng RSDyyyyMMdd + số thứ tự 3 chữ số (vd RSD20260910001)
  studentId: string;
  studentCode: string | null; // mã sinh viên (Student.studentCode), snapshot tại thời điểm ghi nhận
  recordType: ResidencyRecordType;
  buildingId: string | null;
  buildingName: string | null;
  floorId: string | null;
  floorName: string | null;
  roomId: string | null;
  roomCode: string | null;
  bedId: string | null;
  bedCode: string | null;
  oldBuildingName: string | null; // chỉ có ở recordType = 'room_transfer'
  oldRoomCode: string | null;
  oldBedCode: string | null;
  registrationId: string | null; // có giá trị khi recordType = 'new'
  roomTransferRequestId: string | null; // có giá trị khi recordType = 'room_transfer'
  roomCheckoutRequestId: string | null; // có giá trị khi recordType = 'checkout'
  effectiveDate: string;
  endedReason: string | null; // lý do trả phòng, chỉ có ở recordType = 'checkout'
};
```

| Method | Path | Vai trò | Mô tả |
|---|---|---|---|
| GET | `/residency-records/me` | Sinh viên | Nơi ở hiện tại (404 nếu chưa từng nhận phòng, hoặc đã trả phòng) |
| GET | `/residency-records?page=&size=&studentId=&recordType=` | Nhân viên | Toàn bộ lịch sử lưu trú |

"Nơi ở hiện tại" = bản ghi mới nhất theo `effectiveDate` mà `recordType != 'checkout'`.

---

## 11. Trang tổng hợp "Yêu cầu của tôi"

Đã chọn **phương án A** — endpoint tổng hợp:

```http
GET /me/requests?page=&size=&kind=&keyword=&fromDate=&toDate=
```

`kind` là 1 trong `roomTransfer | roomCheckout | supportMaintenance`, bỏ trống = lấy cả 3 loại.
`fromDate`/`toDate` dạng `yyyy-MM-dd`, lọc theo `submittedAt`. `keyword` tìm trong `summary`.

```ts
type StudentRequestSummary = {
  id: string;
  kind: 'roomTransfer' | 'roomCheckout' | 'supportMaintenance';
  summary: string; // = reason (chuyển/trả phòng) hoặc title (hỗ trợ & bảo trì)
  submittedAt: string;
  // roomTransfer: 'pending' | 'awaiting_settlement' | 'approved' | 'rejected' | 'expired' (mục 6.1)
  // roomCheckout: 'pending' | 'approved' | 'rejected'
  // supportMaintenance: 'pending' | 'received' | 'repaired' | 'completed' | 'reopened' | 'rejected' (mục 8.1)
  status: string;
  billId: string | null; // chỉ có giá trị khi có ít nhất 1 Bill phát sinh (mọi kind đều có thể từ 2026-09-12)
  billStatus: BillStatus | null; // 'pending' | 'paid' | 'failed' | 'cancelled' (mục 9.1) — dựng cột "Trạng thái thanh toán" ngay trên bảng, không cần gọi thêm API
};
```

`billId`/`billStatus`:

- `supportMaintenance`: lấy đúng `billId` của yêu cầu (nếu `costResponsibility = 'student'` và có
  chi phí — xem mục 8.1).
- `roomCheckout`: 1 yêu cầu trả phòng **có thể sinh nhiều `Bill`** nếu BQL nhập nhiều `extraCharges`
  lúc `approve` (mục 7.2) — trường hợp đó BE chọn 1 bill đại diện để hiển thị (ưu tiên bill còn
  `pending`/`failed` hơn `paid`/`cancelled`, vì đó là cái sinh viên cần chú ý). Muốn xem **đầy đủ**
  danh sách bill của 1 yêu cầu trả phòng, gọi `GET /room-checkout-requests/{id}` và đọc field
  `bills[]` (mục 7.1).
- `roomTransfer` (**cập nhật 2026-09-12**): `null`/`null` nếu không phát sinh chênh lệch/đền bù
  (`status` đi thẳng `pending → approved`). Nếu có (`status = 'awaiting_settlement'`), áp dụng đúng
  quy tắc chọn bill đại diện như `roomCheckout` ở trên — muốn xem đầy đủ 1-2 hoá đơn tất toán, gọi
  `GET /room-transfer-requests/{id}` và đọc `settlementBills[]` (mục 6.1).

Khi sinh viên bấm "Xem", gọi tiếp `GET /{kind-endpoint}/{id}` tương ứng (mục 6.2/7.2/8.2) để lấy
đầy đủ chi tiết. Kết quả được BE gộp & sắp xếp theo `submittedAt` ở tầng service (không phải UNION
SQL), phân trang chính xác trên tập đã gộp.

---

## 12. Ví dụ dùng fetch/axios

```ts
const BASE_URL = 'http://localhost:8080/api/sdms/v1';

async function uploadAttachment(file: File, token: string) {
  const form = new FormData();
  form.append('file', file);
  const res = await fetch(`${BASE_URL}/attachments`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    body: form,
  });
  return res.json(); // { id, name, size, kind, url, contentType }
}

async function createRoomTransferRequest(token: string, body: {
  desiredBuildingId: string;
  desiredFloorId?: string;
  desiredRoomId: string;
  desiredBedId: string;
  reason: string;
  attachmentIds?: string[];
}) {
  const res = await fetch(`${BASE_URL}/room-transfer-requests`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
    body: JSON.stringify(body),
  });
  if (!res.ok) throw await res.json();
  return res.json();
}
```

---

## 13. Lưu ý quan trọng cho FE

1. `id` trả về từ mọi endpoint tạo/duyệt yêu cầu **là mã hiển thị** — hiển thị thẳng, không cần
   format thêm.
2. Ảnh minh chứng/đính kèm phải upload qua `POST /attachments` **trước**, rồi mới gửi `id` vào
   `attachmentIds`/`evidenceAttachmentIds` — không gửi kèm file trực tiếp trong body JSON tạo yêu
   cầu.
3. `${BASE_URL}${attachment.url}` mới ra URL xem/tải file đầy đủ; endpoint file public, không cần
   Bearer token.
4. Vị trí hiện tại (chuyển phòng, trả phòng, hỗ trợ & bảo trì) luôn do BE tự tra — nếu sinh viên
   chưa từng nhận phòng, các API tạo yêu cầu tương ứng trả `400`.
5. Chuyển phòng và trả phòng đều giới hạn **tối đa 1 yêu cầu `pending`**/sinh viên; chuyển phòng
   còn giới hạn thêm **tối đa 1 yêu cầu `awaiting_settlement`** (chưa tất toán xong) cùng lúc; hỗ
   trợ & bảo trì thì không giới hạn.
6. `PricingPeriod` gửi lên là chuỗi `"6months"`/`"1year"` (không phải số tháng).
7. `hasSignature` trong `POST /check-in/{id}/submit` phải là `true`, và mọi tài sản phải khác
   `"unchecked"`, nếu không sẽ nhận `400`.
8. Toàn bộ ngày dạng "chỉ ngày" (`expectedCheckoutDate`, `fromDate`, `toDate`...) dùng định dạng
   `yyyy-MM-dd`.

---

## 14. Bảng tổng hợp toàn bộ endpoint

| # | Method | Path | Vai trò | Mô tả |
|---|---|---|---|---|
| 1 | POST | `/registrations` | Sinh viên | Tạo đăng ký KTX |
| 2 | GET | `/registrations/me` | Sinh viên | Đăng ký gần nhất của tôi |
| 3 | POST | `/registrations/{id}/pay` | Sinh viên | Xác nhận thanh toán ngay → tự hoàn tất, không qua duyệt |
| 4 | POST | `/registrations/{id}/cancel` | Sinh viên | Tự huỷ đăng ký (trước khi thanh toán) |
| 5 | GET | `/registrations/{id}` | Cả 2 | Chi tiết đăng ký |
| 6 | GET | `/registrations` | Nhân viên | Danh sách + lọc |
| 7 | PUT | `/registrations/{id}/approve` | Nhân viên | Duyệt (chỉ dùng cho bản ghi ngoại lệ còn kẹt ở `paid`) |
| 8 | PUT | `/registrations/{id}/reject` | Nhân viên | Từ chối |
| 9 | GET | `/check-in/me` | Sinh viên | Biên bản nhận phòng đang chờ xử lý |
| 10 | PUT | `/check-in/{id}/assets/{assetId}` | Sinh viên | Đánh giá 1 tài sản bàn giao |
| 11 | POST | `/check-in/{id}/submit` | Sinh viên | Xác nhận nhận phòng, khoá biên bản |
| 12 | POST | `/check-in/{id}/room-transfer-request` | Sinh viên | Gửi yêu cầu chuyển phòng từ nhận phòng có sự cố |
| 13 | POST | `/room-transfer-requests` | Sinh viên | Tạo yêu cầu chuyển phòng |
| 14 | GET | `/room-transfer-requests/me` | Sinh viên | Danh sách của tôi |
| 15 | GET | `/room-transfer-requests/{id}` | Cả 2 | Chi tiết |
| 16 | GET | `/room-transfer-requests/{id}/price-preview` | Cả 2 | Xem trước chênh lệch giá khi còn `pending` |
| 17 | GET | `/room-transfer-requests/price-preview?desiredRoomId=` | Sinh viên | Xem trước chênh lệch giá trước khi tạo yêu cầu |
| 18 | GET | `/room-transfer-requests` | Nhân viên | Danh sách + lọc toàn hệ thống |
| 19 | GET | `/room-transfer-requests/{id}/asset-checklist` | Nhân viên | Danh sách tài sản phòng cũ cần kiểm tra trước khi duyệt |
| 20 | PUT | `/room-transfer-requests/{id}/approve` | Nhân viên | Duyệt kèm kiểm tra tài sản — có thể chuyển `awaiting_settlement` nếu phát sinh tất toán |
| 21 | PUT | `/room-transfer-requests/{id}/reject` | Nhân viên | Từ chối |
| 22 | PUT | `/room-transfer-requests/{id}/force-complete` | Nhân viên | Xác nhận hoàn tất chuyển phòng ngoài quy trình dù chưa tất toán |
| 23 | PUT | `/room-transfer-requests/{id}/mark-refunded` | Nhân viên | Xác nhận đã hoàn trả tiền thừa cho sinh viên (phòng mới rẻ hơn) |
| 24 | POST | `/room-checkout-requests` | Sinh viên | Tạo yêu cầu trả phòng |
| 25 | GET | `/room-checkout-requests/me` | Sinh viên | Danh sách của tôi |
| 26 | GET | `/room-checkout-requests/{id}` | Cả 2 | Chi tiết |
| 27 | GET | `/room-checkout-requests` | Nhân viên | Danh sách + lọc toàn hệ thống |
| 28 | PUT | `/room-checkout-requests/{id}/approve` | Nhân viên | Duyệt (tự hoàn tất trả phòng **+ tự quyết toán chi phí/cọc**) |
| 29 | PUT | `/room-checkout-requests/{id}/reject` | Nhân viên | Từ chối |
| 30 | POST | `/support-maintenance-requests` | Sinh viên | Tạo yêu cầu hỗ trợ & bảo trì |
| 31 | GET | `/support-maintenance-requests/me` | Sinh viên | Danh sách của tôi (tự auto-confirm nếu quá hạn) |
| 32 | GET | `/support-maintenance-requests/{id}` | Cả 2 | Chi tiết (tự auto-confirm nếu quá hạn) |
| 33 | GET | `/support-maintenance-requests` | Nhân viên | Danh sách + lọc toàn hệ thống |
| 34 | PUT | `/support-maintenance-requests/{id}/receive` | Nhân viên | Tiếp nhận (thay cho `approve` cũ — **đã xoá**) |
| 35 | PUT | `/support-maintenance-requests/{id}/reject` | Nhân viên | Từ chối |
| 36 | PUT | `/support-maintenance-requests/{id}/repair` | Nhân viên | Đánh dấu đã sửa chữa, kèm chi phí → tự sinh `Bill` |
| 37 | PUT | `/support-maintenance-requests/{id}/confirm` | Sinh viên | Xác nhận kết quả sửa chữa (`done`/`not_done`) |
| 38 | GET | `/bills/me` | Sinh viên | Lịch sử tài chính — hoá đơn của tôi |
| 39 | GET | `/bills/{id}` | Cả 2 | Chi tiết 1 hoá đơn |
| 40 | POST | `/bills/{id}/payment` | Sinh viên | Thanh toán (mô phỏng, giống `/registrations/{id}/pay`) — nếu hoá đơn thuộc 1 yêu cầu chuyển phòng đang chờ tất toán, tự đồng bộ hoàn tất chuyển phòng khi đủ điều kiện |
| 41 | GET | `/bills` | Nhân viên | Danh sách + lọc toàn hệ thống |
| 42 | GET | `/residency-records/me` | Sinh viên | Nơi ở hiện tại |
| 43 | GET | `/residency-records` | Nhân viên | Lịch sử lưu trú toàn hệ thống |
| 44 | GET | `/me/requests` | Sinh viên | Danh sách tổng hợp 3 loại yêu cầu |
| 45 | POST | `/attachments` | Cả 2 | Upload file đính kèm dùng chung |

---

## 15. Current project status

Backend hiện đã hỗ trợ đầy đủ các endpoint ở mục 14, cùng với:

- `BedStatus` có thêm giá trị `reserved` (giữ chỗ khi đăng ký chưa được duyệt, và tái sử dụng để
  giữ chỗ giường đích khi 1 yêu cầu chuyển phòng đang `awaiting_settlement`).
- Entity mới: `Registration`, `CheckInRecord` + `CheckInAssetEvaluation`, `RoomTransferRequest` +
  `RoomTransferAssetEvaluation`, `RoomCheckoutRequest`, `SupportMaintenanceRequest`,
  `ResidencyRecord`, `Attachment`, `Bill` (mục 9).
- File tĩnh phục vụ qua `GET /files/**` (public), lưu tại thư mục cấu hình bởi
  `app.upload.dir` (mặc định `uploads/`, có thể trỏ bằng biến môi trường `UPLOAD_DIR`).
- Hạn thanh toán đăng ký cấu hình qua `app.registration.payment-deadline-hours` (mặc định `72`).
- Số ngày tự động xác nhận sửa chữa cấu hình qua `app.support-maintenance.auto-confirm-days` (mặc
  định `7`, biến môi trường `SUPPORT_MAINTENANCE_AUTO_CONFIRM_DAYS`).
- Hạn thanh toán tất toán chuyển phòng cấu hình qua `app.room-transfer.settlement-deadline-days`
  (mặc định `3`, biến môi trường `ROOM_TRANSFER_SETTLEMENT_DEADLINE_DAYS`) — xem mục 6.4-6.6 và
  `quy-trinh-chuyen-phong.md`.

Các API Buildings/Floors/Rooms/Beds/Assets (`FACILITIES_FE_INTEGRATION.md`) và Students
(`FE_STUDENT_INTEGRATION.md`) không đổi, vẫn dùng như tài liệu tương ứng.
