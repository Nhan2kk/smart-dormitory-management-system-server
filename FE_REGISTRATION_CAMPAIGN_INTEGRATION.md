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
- `audiences` có ít nhất 1 phần tử. Với **mỗi** đối tượng:
  - `registrationStart`/`registrationEnd` nằm trong khoảng đăng ký của đợt, `registrationStart < registrationEnd`;
  - **MỚI**: `checkInStart < checkInEnd` và `checkInEnd > registrationEnd` của chính đối tượng đó;
  - `quota >= 1`, `audienceCode` không trùng; mã `ALL` không dùng chung với mã khác.
- Tổng `quota` các đối tượng phải bằng `totalQuota`.

Không còn ràng buộc hạn thanh toán / kỳ lưu trú.

### Quy tắc thao tác

- **Sửa** chỉ khi đợt `UPCOMING`, chưa có đơn nào (`hasRegistrations = false`). Gửi kèm `version`; nếu lệch BE trả `409` "vui lòng tải lại", FE gọi lại `details`.
- **Đóng sớm** chỉ khi `OPEN`. **Hủy** chỉ khi chưa có đơn nào.
- Không có nháp hay công bố: tạo hợp lệ là có hiệu lực, tự mở theo `registrationStart`.

### Gợi ý UI form

Form chung: Tên đợt, giờ mở/đóng đăng ký, tổng chỉ tiêu, phạm vi tòa, hướng dẫn nhận phòng, mô tả. Mục **Phân bổ đối tượng đăng ký**: mỗi dòng gồm mã nhóm, mở đăng ký, đóng đăng ký, **bắt đầu nhận phòng**, **kết thúc nhận phòng**, chỉ tiêu; hiển thị tổng chỉ tiêu các dòng so với tổng đợt.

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

## 5. Chưa thực hiện ở BE

- `POST /student/registrations` (đặt giường) **chưa** kiểm tra đợt: BE vẫn nhận đăng ký ngoài đợt. Hiện việc chặn khi `state != 'OPEN'` chỉ ở FE.
- Chưa xác định nhóm của sinh viên và chưa trừ chỉ tiêu theo nhóm.
- Cột cũ (`academic_year`, `semester`, `payment_*`, `check_in_*`, `stay_*`) trong bảng `registration_campaigns` sẽ còn tồn tại ở DB đã chạy trước đó (Hibernate `update` không xóa cột). Các đợt cũ sẽ có `checkInStart/checkInEnd` của đối tượng là `null`; nên xóa dữ liệu thử hoặc tạo lại đợt.
