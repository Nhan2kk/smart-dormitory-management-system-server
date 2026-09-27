# Frontend Integration Guide - Cấu hình đợt đăng ký KTX

Base URL: `http://localhost:8080/api/sdms/v1`. Mọi API dưới đây là **POST**, dùng JWT Bearer. Thời gian là ISO-8601 có offset (ví dụ `2026-08-01T08:00:00+07:00`), hiển thị theo `Asia/Ho_Chi_Minh`.

## 1. Thay đổi so với bản trước (FE cần sửa)

| Hạng mục | Thay đổi |
|---|---|
| Năm học, học kỳ | **Bỏ** `academicYear`, `semester` ở form, response và bộ lọc `/search` |
| Kỳ lưu trú | **Bỏ** `stayStart`, `stayEnd` |
| Thanh toán | **Bỏ** `paymentMode`, `paymentWindowMinutes`, `paymentDeadline` (không còn mục "Cách tính hạn thanh toán" và "Hạn thanh toán") |
| Nhận phòng | **Bỏ** `checkInStart`, `checkInEnd` ở cấp đợt. Mỗi đối tượng trong `audiences` có thêm `checkInStart`, `checkInEnd` |
| Giữ nguyên | `checkInInstructions` (hướng dẫn nhận phòng) vẫn ở cấp đợt |

Gửi các field đã bỏ lên BE thì bị bỏ qua, nhưng nên xóa khỏi form và type.

**Cập nhật mới:** mỗi đợt giờ chỉ được cấu hình **đúng một** nhóm đối tượng, mã bắt buộc là `"ALL"` (BE tự chuẩn hóa hoa/thường và tự chèn mã `ALL`, nhưng FE nên gửi đúng `"ALL"` và bỏ nút "Thêm nhóm"). Đây là giới hạn tạm thời vì BE chưa xác định được sinh viên thuộc nhóm nào từ hồ sơ học tập; xem mục 6. `POST /student/registrations` (đặt giường) nay **bắt buộc** kèm `campaignId` và bị BE kiểm tra ngược lại đợt — xem mục 6.

## 2. Types

```ts
type ScopeType = 'ALL_BUILDINGS' | 'SELECTED_BUILDINGS';
type CampaignStatus = 'UPCOMING' | 'OPEN' | 'CLOSED' | 'CANCELLED';

type CampaignAudience = {
  audienceCode: string;          // 'ALL' hoặc mã nhóm, tối đa 30 ký tự
  registrationStart: string;     // giờ mở đăng ký của nhóm
  registrationEnd: string;       // giờ đóng đăng ký của nhóm
  checkInStart: string;          // MỚI: bắt đầu nhận phòng của nhóm
  checkInEnd: string;            // MỚI: kết thúc nhận phòng của nhóm
  quota: number;
};

type CampaignSaveRequest = {
  name: string;
  registrationStart: string;
  registrationEnd: string;
  checkInInstructions?: string | null;
  totalQuota: number;
  scopeType?: ScopeType;              // mặc định ALL_BUILDINGS
  selectedBuildingIds?: string[];     // chỉ khi SELECTED_BUILDINGS
  audiences: CampaignAudience[];
  description?: string | null;
  version?: number;                   // BẮT BUỘC khi update, lấy từ response mới nhất
};

type CampaignResponse = {
  id: string;
  code: string;
  name: string;
  registrationStart: string;
  registrationEnd: string;
  checkInInstructions: string | null;
  totalQuota: number;
  scopeType: ScopeType;
  selectedBuildingIds: string[];
  audiences: CampaignAudience[];
  description: string | null;
  status: CampaignStatus;
  registeredCount: number;
  hasRegistrations: boolean;          // true thì ẩn nút Sửa/Hủy
  createdBy: string;
  createdAt: string;
  updatedAt: string;
  closedEarlyAt: string | null;
  cancelledAt: string | null;
  version: number;
};
```

## 3. API quản lý

Quyền: `ADMIN` hoặc `EMPLOYEE` có `dot_dang_ky.quan_ly`.

| API | Body | Trả về |
|---|---|---|
| `POST /management/registration-campaigns/search` | `{ page?, size?, keyword?, status?, fromDate?, toDate? }` | `PageResponse<CampaignResponse>` |
| `POST /management/registration-campaigns/details` | `{ id }` | `CampaignResponse` |
| `POST /management/registration-campaigns` | `CampaignSaveRequest` | `201` + `CampaignResponse` |
| `POST /management/registration-campaigns/{id}/update` | `CampaignSaveRequest` (kèm `version`) | `CampaignResponse` |
| `POST /management/registration-campaigns/{id}/close` | không | `CampaignResponse` |
| `POST /management/registration-campaigns/{id}/cancel` | không | `CampaignResponse` |

Search: `page` từ 0, `size` 1..100 (mặc định 20), `status` = `ALL | UPCOMING | OPEN | CLOSED | CANCELLED`, `fromDate`/`toDate` dạng `yyyy-MM-dd` lọc theo ngày mở đăng ký. **Không còn** `academicYear`, `semester`.

### Ví dụ tạo đợt

```json
{
  "name": "Đăng ký KTX đợt 1",
  "registrationStart": "2026-08-01T08:00:00+07:00",
  "registrationEnd": "2026-08-20T23:59:00+07:00",
  "checkInInstructions": "Mang CCCD gốc và thẻ sinh viên",
  "totalQuota": 1500,
  "scopeType": "ALL_BUILDINGS",
  "audiences": [
    {
      "audienceCode": "ALL",
      "registrationStart": "2026-08-01T08:00:00+07:00",
      "registrationEnd": "2026-08-20T23:59:00+07:00",
      "checkInStart": "2026-08-25T07:30:00+07:00",
      "checkInEnd": "2026-09-05T17:00:00+07:00",
      "quota": 1500
    }
  ]
}
```

### Quy tắc validate (BE trả `400` kèm message tiếng Việt, `409` khi xung đột)

- `name` bắt buộc, tối đa 255 ký tự.
- `registrationStart < registrationEnd` và `registrationEnd` còn ở tương lai.
- `totalQuota >= 1` và không vượt số giường khả dụng trong phạm vi tòa đã chọn.
- `scopeType = ALL_BUILDINGS` thì không gửi `selectedBuildingIds`; `SELECTED_BUILDINGS` thì danh sách không rỗng, không trùng, tòa phải đang hoạt động.
- `audiences` phải có **đúng 1 phần tử**, `audienceCode` phải là `"ALL"` (không phân biệt hoa/thường). Gửi nhiều hơn 1 nhóm hoặc mã khác `ALL` bị BE trả `400`.
  - `registrationStart`/`registrationEnd` của nhóm nằm trong khoảng đăng ký của đợt, `registrationStart < registrationEnd`;
  - `checkInStart < checkInEnd` và `checkInEnd > registrationEnd` của chính nhóm đó;
  - `quota` phải bằng đúng `totalQuota` của đợt (vì chỉ có 1 nhóm, quota nhóm = quota đợt).

Không còn ràng buộc hạn thanh toán / kỳ lưu trú.

### Quy tắc thao tác

- **Sửa** chỉ khi đợt `UPCOMING`, chưa có đơn nào (`hasRegistrations = false`). Gửi kèm `version`; nếu lệch BE trả `409` "vui lòng tải lại", FE gọi lại `details`.
- **Đóng sớm** chỉ khi `OPEN`. **Hủy** chỉ khi chưa có đơn nào.
- Không có nháp hay công bố: tạo hợp lệ là có hiệu lực, tự mở theo `registrationStart`.

### Gợi ý UI form

Form chung: Tên đợt, giờ mở/đóng đăng ký, tổng chỉ tiêu, phạm vi tòa, hướng dẫn nhận phòng, mô tả. Mục **Phân bổ đối tượng đăng ký** hiện chỉ còn **một dòng cố định "Tất cả" (ALL)**, không cho thêm/xóa nhóm: mở đăng ký, đóng đăng ký (nên mặc định = giờ mở/đóng của đợt), **bắt đầu nhận phòng**, **kết thúc nhận phòng**, và chỉ tiêu (nên tự đồng bộ = tổng chỉ tiêu đợt, ẩn ô nhập riêng nếu muốn đơn giản UI).

## 4. API sinh viên: trang "Đăng ký KTX"

Quyền: `STUDENT` có `dang_ky.xem`.

`POST /student/registration-campaigns/current` (không body)

```ts
type StudentCampaignState = {
  state: 'OPEN' | 'UPCOMING' | 'NONE';
  message: string | null;   // có sẵn khi UPCOMING/NONE
  campaign: {
    id: string;
    code: string;
    name: string;
    registrationStart: string;
    registrationEnd: string;
    checkInInstructions: string | null;
    scopeType: ScopeType;
    selectedBuildingIds: string[];
    audiences: {
      audienceCode: string;
      registrationStart: string;
      registrationEnd: string;
      checkInStart: string;
      checkInEnd: string;
    }[];
    description: string | null;
  } | null;
};
```

Cách BE chọn đợt: ưu tiên đợt **đang mở** (kết thúc sớm nhất); nếu không có thì lấy đợt **sắp diễn ra gần nhất**. Đợt đã hủy hoặc đóng sớm bị loại.

Hành vi màn hình:

| `state` | Hiển thị |
|---|---|
| `OPEN` | Cho phép chọn giường và đăng ký; hiện các nhóm, thời gian nhận phòng, hướng dẫn nhận phòng từ `campaign` |
| `UPCOMING` | **Ẩn form đăng ký**, hiện `message`: *"Chưa tới đợt đăng ký, đợt đăng ký gần nhất bắt đầu từ ngày 01/08/2026 đến ngày 20/08/2026"* |
| `NONE` | Hiện `message`: *"Hiện chưa có đợt đăng ký KTX nào"* |

Lưu ý:

- `message` do BE dựng, ngày theo `dd/MM/yyyy` múi giờ Việt Nam. FE có thể tự dựng từ `campaign.registrationStart/End` nếu muốn đổi câu chữ.
- Gọi lại API khi mở trang; nếu `UPCOMING`, đếm ngược tới `registrationStart` rồi gọi lại (trạng thái do BE tính theo giờ máy chủ, không dựa vào giờ trình duyệt).

## 5. Đặt giường theo đợt — `POST /student/registrations`

**Đã triển khai.** `campaignId` giờ **bắt buộc**. BE tự kiểm tra lại mọi điều kiện, FE không được coi việc ẩn nút ở bước 4 là đủ.

```ts
type RegistrationRequest = {
  campaignId: string;   // MỚI, bắt buộc — lấy từ campaign.id ở mục 4
  buildingId: string;
  floorId: string;
  roomId: string;
  bedId: string;
  pricingPeriod: string;
};
```

FE lấy `campaignId` từ `campaign.id` trả về ở `POST /student/registration-campaigns/current` (mục 4) và gửi kèm khi đặt giường. Chỉ hiện form đặt giường khi `state === 'OPEN'`.

BE kiểm tra theo thứ tự, trả `400`/`409` kèm message tiếng Việt nếu vi phạm:

1. Sinh viên chưa có đăng ký nào đang hoạt động (`PENDING_PAYMENT`/`PAID`/`APPROVED`) — giữ nguyên quy tắc cũ, không liên quan đợt.
2. Đợt tồn tại, chưa hủy, chưa đóng sớm, và thời điểm hiện tại nằm trong khoảng đăng ký của **nhóm "ALL"** của đợt đó (không chỉ khoảng của đợt) — BE khóa bản ghi đợt trong lúc xử lý để hai request cùng lúc không cùng vượt chỉ tiêu.
3. Tòa đã chọn nằm trong phạm vi đợt (`scopeType`/`selectedBuildingIds`), nếu không trả `400` "Tòa không thuộc phạm vi đợt đăng ký".
4. Số đơn đang chiếm chỗ của đợt (`PENDING_PAYMENT`/`PAID`/`APPROVED`) chưa đạt `totalQuota`, nếu đã đủ trả `409` "Đợt đăng ký đã hết chỉ tiêu".
5. Giường còn `AVAILABLE` (như cũ).

Response `RegistrationResponse` có thêm `campaignId`, `campaignCode` để FE hiển thị/kiểm tra chéo.

**Lưu ý khi tích hợp:**

- Nếu gọi đặt giường mà không kèm `campaignId`, BE trả `400` "campaignId không được để trống" — cần deploy FE cùng lúc với BE, không gọi API cũ thiếu field này.
- Vẫn gọi lại `POST /student/registration-campaigns/current` ngay trước khi cho bấm "Đăng ký" để tránh dùng `campaignId` của một đợt đã đóng/hủy từ lâu (ví dụ tab bị treo).
- Nếu nhận `409` "Đợt đăng ký đã hết chỉ tiêu" hoặc "Giường đã được chọn bởi sinh viên khác", gọi lại API xem sơ đồ giường và `current` để làm mới danh sách trống.

## 6. Còn hạn chế / chưa thực hiện ở BE

- **Chưa xác định nhóm đối tượng của sinh viên từ hồ sơ học tập.** Vì vậy mỗi đợt hiện chỉ được tạo với đúng một nhóm mã `"ALL"` (xem mục 3), và BE luôn đối chiếu sinh viên với nhóm `ALL` này — không có khái niệm "sinh viên không đủ điều kiện nhóm". Khi luồng suy ra nhóm từ dữ liệu học tập được chốt, ràng buộc 1-nhóm-ALL sẽ được gỡ và tài liệu này sẽ cập nhật lại.
- Cột cũ (`academic_year`, `semester`, `payment_*`, `check_in_*`, `stay_*`) trong bảng `registration_campaigns` sẽ còn tồn tại ở DB đã chạy trước đó (Hibernate `update` không xóa cột). Các đợt cũ sẽ có `checkInStart/checkInEnd` của đối tượng là `null`; nên xóa dữ liệu thử hoặc tạo lại đợt.
- Chưa có tác vụ nền thu hồi đơn `PENDING_PAYMENT` quá hạn thanh toán và chưa tích hợp thanh toán thật (SePay) — sinh viên vẫn tự xác nhận thanh toán qua `POST /student/registrations/{id}/payment` như trước.
