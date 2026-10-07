# Frontend Integration Guide - Student Management API

## 1. Base URL

Current backend base URL:

```text
http://localhost:8080/api/sdms/v1
```

Nếu frontend đang gọi theo route `/api/v1`, cần thêm proxy hoặc đổi base URL về `/api/sdms/v1` để khớp với backend hiện tại.

---

## 2. Authentication

Các endpoint liên quan đến sinh viên yêu cầu JWT Bearer token.

```http
Authorization: Bearer <access_token>
```

---

## 3. Student Object

```ts
type Student = {
  id: string;
  studentCode: string;
  fullName: string;
  gender: 'male' | 'female' | 'other';
  dateOfBirth: string | null;
  cccd?: string | null;
  email?: string | null;
  phone?: string | null;
  address?: string | null;
  faculty?: string | null;
  course?: string | null;
  emergencyContact?: string | null;
  roomNumber?: string | null;
  residencyStatus: 'resident' | 'checked_out' | 'pending';
  startDate?: string | null;
  endDate?: string | null;
  notes?: string | null;
  status: 'active' | 'reserved' | 'inactive';
  createdAt: string;
};
```

### Mappings từ backend

- `gender`:
  - `Nam` -> `male`
  - `Nữ` -> `female`
  - không xác định -> `other`
- `status`:
  - `ACTIVE` -> `active`
  - `RESERVED` -> `reserved`
  - `INACTIVE` -> `inactive`
- `residencyStatus`:
  - `ACTIVE` + roomNumber != null -> `resident`
  - `RESERVED` -> `pending`
  - `INACTIVE` -> `checked_out`

---

## 4. API List

### 4.1. Get student list with pagination

#### GET

```http
GET /students?page=0&size=10&keyword=Nguyễn Văn A&faculty=CNTT&course=K62&roomNumber=A101&residencyStatus=resident
```

#### Response

```json
{
  "content": [
    {
      "id": "d2b2a1df-...",
      "studentCode": "SV001",
      "fullName": "Nguyễn Văn A",
      "gender": "male",
      "dateOfBirth": "2002-05-10",
      "cccd": null,
      "email": "nguyenvana@example.com",
      "phone": "0900000001",
      "address": "TP.HCM",
      "faculty": "Công nghệ thông tin",
      "course": "K62",
      "emergencyContact": null,
      "roomNumber": "A101",
      "residencyStatus": "resident",
      "startDate": null,
      "endDate": null,
      "notes": null,
      "status": "active",
      "createdAt": "2026-08-30T09:30:12Z"
    }
  ],
  "page": 0,
  "size": 10,
  "totalElements": 150,
  "totalPages": 15,
  "first": true,
  "last": false
}
```

---

### 4.2. Search with POST body

#### POST

```http
POST /students/searchRequest
```

#### Request body

```json
{
  "page": 0,
  "size": 10,
  "keyword": "Nguyễn Văn A",
  "status": "ACTIVE",
  "faculty": "Công nghệ thông tin",
  "course": "K62",
  "roomNumber": "A101",
  "residencyStatus": "resident"
}
```

#### Notes

- `status` dùng cho giá trị enum của hệ thống: `ACTIVE | RESERVED | INACTIVE`
- `residencyStatus` dùng cho FE query theo lưu trú: `resident | checked_out | pending`
- Nếu không filter, để `null` hoặc bỏ field đi

#### Response

Tương tự format `PageResponse` như phần trên.

---

### 4.3. Statistics API

#### GET

```http
GET /students/statistics
```

#### Response

```json
{
  "totalStudents": 1500,
  "maleCount": 800,
  "femaleCount": 700
}
```

Dùng API này để render phần header thống kê trên trang danh sách sinh viên.

---

### 4.4. Student detail API

#### GET

```http
GET /students/{id}
```

#### Response

```json
{
  "id": "d2b2a1df-...",
  "studentCode": "SV001",
  "fullName": "Nguyễn Văn A",
  "gender": "male",
  "dateOfBirth": "2002-05-10",
  "cccd": null,
  "email": "nguyenvana@example.com",
  "phone": "0900000001",
  "address": "TP.HCM",
  "faculty": "Công nghệ thông tin",
  "course": "K62",
  "emergencyContact": null,
  "roomNumber": "A101",
  "residencyStatus": "resident",
  "startDate": null,
  "endDate": null,
  "notes": null,
  "status": "active",
  "createdAt": "2026-08-30T09:30:12Z"
}
```

---

### 4.5. Thêm, nhập và xuất Excel

Tất cả dùng `POST`. Tài khoản đăng nhập của sinh viên mới là mã sinh viên (viết hoa), mật khẩu ban đầu cũng là mã sinh viên.

| API | Quyền | Body | Trả về |
|---|---|---|---|
| `/management/students/create` | `sinh_vien.cap_nhat` | `StudentCreateRequest` | `201` + `StudentResponse`; `400` sai dữ liệu, `409` trùng mã/CCCD |
| `/management/students/import` | `sinh_vien.cap_nhat` | `{ rows: [{ rowNumber, student: StudentCreateRequest }] }` (tối đa 1000 dòng) | `{ total, created, errors: [{ rowNumber, studentCode, message }] }` |
| `/management/students/import-template` | `sinh_vien.cap_nhat` | `{ accentColor? }` | File `.xlsx` mẫu (sheet nhập liệu + sheet hướng dẫn) |
| `/management/students/export` | `sinh_vien.xuat_du_lieu` | Bộ lọc như `searchRequest` (không có `page/size`) + `accentColor?` | File `.xlsx` toàn bộ sinh viên khớp lọc (tối đa 20.000 dòng) |

`StudentCreateRequest`: `studentCode`*, `fullName`*, `gender`* (`male`/`female`/`other`), `dateOfBirth` (`yyyy-MM-dd`), `cccd` (9 hoặc 12 số), `email`, `phone` (10–11 số, bắt đầu bằng 0), `address`, `faculty`, `major`, `className`, `course`, `notes`.

- FE đọc file Excel trên trình duyệt (`features/students/utils/student-import.ts`), cho người dùng xem trước rồi chỉ gửi các dòng hợp lệ. BE vẫn kiểm tra lại từng dòng: dòng sai hoặc trùng mã sinh viên / tên đăng nhập / CCCD bị bỏ qua và trả lý do, các dòng còn lại vẫn được tạo.
- Cột của file mẫu khai báo ở `service/excel/StudentImportColumn`. Đổi tên cột thì sửa cả bảng `HEADER_FIELDS` ở FE.
- `accentColor` (`#rrggbb`) là màu sidebar người dùng đang chọn, dùng để tô tiêu đề file; bỏ trống thì dùng màu mặc định `#0d1e4c`.

## 5. Example axios usage

```ts
const BASE_URL = 'http://localhost:8080/api/sdms/v1';

const getStudents = async (params?: {
  page?: number;
  size?: number;
  keyword?: string | null;
  faculty?: string | null;
  course?: string | null;
  roomNumber?: string | null;
  residencyStatus?: 'resident' | 'checked_out' | 'pending' | null;
}) => {
  const token = localStorage.getItem('accessToken');

  const response = await fetch(`${BASE_URL}/students/searchRequest`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
    },
    body: JSON.stringify({
      page: params?.page ?? 0,
      size: params?.size ?? 10,
      keyword: params?.keyword ?? null,
      faculty: params?.faculty ?? null,
      course: params?.course ?? null,
      roomNumber: params?.roomNumber ?? null,
      residencyStatus: params?.residencyStatus ?? null,
    }),
  });

  return response.json();
};
```

---

## 6. Lưu ý quan trọng cho FE

1. `roomNumber`, `faculty`, `course`, `cccd`, `emergencyContact`, `startDate`, `endDate`, `notes` có thể là `null`.
2. Không dùng chuỗi rỗng `""` cho trường optional.
3. `status` và `residencyStatus` là 2 khái niệm khác nhau:
   - `status` = trạng thái tài khoản / hồ sơ
   - `residencyStatus` = trạng thái lưu trú
4. Nên dùng `GET /students/statistics` thay vì tự tính đếm trên current page.
5. Nếu Frontend đang dùng route `/api/v1`, hãy đổi hoặc thêm proxy để trỏ đến `/api/sdms/v1`.

---

## 7. Current project status

Backend hiện đã hỗ trợ:

- `GET /students`
- `POST /students/searchRequest` and `/students/search`
- `GET /students/statistics`
- `GET /students/{id}`

Đây là các API phù hợp với module quản lý sinh viên của FE.
