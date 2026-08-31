# Frontend Integration Guide - Facilities API (Buildings / Floors / Rooms / Assets)

Tài liệu này mô tả các API đã được backend triển khai dựa trên `facilities_api_requirements.md`.

## 1. Base URL

```text
http://localhost:8080/api/sdms/v1
```

Tài liệu yêu cầu ban đầu dùng tiền tố `/api/v1/...`. Backend hiện tại dùng context-path
`/api/sdms/v1`, vì vậy các route bên dưới **không** có tiền tố `/api/v1` — chỉ cần nối trực tiếp
vào base URL trên (giống cách module Student/Employee đang hoạt động).

## 2. Authentication

Toàn bộ API bên dưới yêu cầu JWT Bearer token (đăng nhập qua `POST /auth/login`):

```http
Authorization: Bearer <access_token>
```

## 3. Định dạng lỗi chung

```json
{
  "timestamp": "2026-08-30T09:30:12Z",
  "status": 400,
  "error": "Bad Request",
  "message": "name không được để trống",
  "path": "/api/sdms/v1/buildings"
}
```

- `400` — validate lỗi hoặc tham chiếu (buildingId/floorId/roomId) không hợp lệ.
- `404` — không tìm thấy bản ghi.
- `409` — xung đột nghiệp vụ (mã trùng, xóa khi còn dữ liệu con, giường đang có người ở...).

## 4. Định dạng phân trang chung (`PageResponse<T>`)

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

---

## 5. Quản lý Tòa (Buildings)

### 5.1 Building Object

```ts
type Building = {
  id: string;
  name: string;
  floors: number;         // tổng số tầng — tự tính từ dữ liệu Floor
  rooms: number;           // tổng số phòng — tự tính từ dữ liệu Room
  occupiedRooms: number;   // số phòng có >=1 giường đang ở
  occupancyRate: number;   // occupiedRooms / rooms * 100 (làm tròn 1 chữ số thập phân)
  status: 'active' | 'inactive';
  baseRoomPrice: number;
};
```

`floors`, `rooms`, `occupiedRooms`, `occupancyRate` là các trường **tính toán động** mỗi lần gọi
API (không lưu trong DB), nên luôn phản ánh đúng dữ liệu hiện tại — FE không cần tự tính lại.

### 5.2 APIs

| Method | Path | Ghi chú |
|---|---|---|
| GET | `/buildings?page=0&size=10&keyword=&status=` | `status`: `active` \| `inactive` \| bỏ trống |
| GET | `/buildings/{id}` | Chi tiết 1 tòa |
| POST | `/buildings` | Tạo tòa mới |
| PUT | `/buildings/{id}` | Cập nhật tòa |
| DELETE | `/buildings/{id}` | Xóa tòa (chỉ khi tòa **chưa có** tầng/phòng nào, nếu không trả `409` — hãy đổi `status` sang `inactive` thay vì xóa) |

### 5.3 Request body (POST/PUT)

```json
{
  "name": "Tòa A",
  "status": "active",
  "baseRoomPrice": 1500000
}
```

`status` optional — nếu bỏ trống, mặc định `active` khi tạo mới, giữ nguyên khi cập nhật.

### 5.4 Response mẫu

```json
{
  "id": "b1e2c3d4-...",
  "name": "Tòa A",
  "floors": 5,
  "rooms": 50,
  "occupiedRooms": 40,
  "occupancyRate": 80.0,
  "status": "active",
  "baseRoomPrice": 1500000
}
```

---

## 6. Quản lý Tầng (Floors)

### 6.1 Floor Object

```ts
type Floor = {
  id: string;
  name: string;
  symbol: string | null;
  buildingId: string;
  buildingName: string;
  rooms: number;           // tổng số phòng trên tầng
  beds: number;             // tổng số giường trên tầng
  occupancyRate: number;    // occupiedBeds / beds * 100 (làm tròn 1 chữ số thập phân)
  status: 'active' | 'empty' | 'maintenance' | 'disabled';
  template: string | null;
  baseRoomPrice: number | null; // null nghĩa là kế thừa baseRoomPrice của tòa (BE đã tự fallback khi trả response)
};
```

Lưu ý: khác với Building (tính `occupancyRate` theo số **phòng** có người ở), Floor tính
`occupancyRate` theo số **giường** đang có người ở trên tổng số giường của tầng.

### 6.2 APIs

| Method | Path | Ghi chú |
|---|---|---|
| GET | `/floors?page=0&size=10&buildingId=&status=&keyword=` | lọc theo tòa / trạng thái / tên-ký hiệu tầng |
| GET | `/floors/{id}` | Chi tiết 1 tầng |
| POST | `/floors` | Tạo tầng mới |
| PUT | `/floors/{id}` | Cập nhật tầng |
| DELETE | `/floors/{id}` | Xóa tầng (chỉ khi tầng **chưa có** phòng nào, nếu không trả `409`) |

### 6.3 Request body (POST/PUT)

```json
{
  "name": "Tầng 1",
  "symbol": "T1",
  "buildingId": "b1e2c3d4-...",
  "status": "active",
  "template": "layout-1",
  "baseRoomPrice": 1500000
}
```

`baseRoomPrice` optional — để trống nếu muốn tầng dùng chung giá với tòa.

---

## 7. Quản lý Phòng & Giường (Rooms & Beds)

### 7.1 Room / Bed Object

```ts
type Bed = {
  id: string;
  code: string;
  status: 'available' | 'occupied' | 'maintenance';
  studentId: string | null;
  studentName: string | null; // null nếu giường trống
};

type Room = {
  id: string;
  code: string;
  buildingId: string;
  buildingName: string;
  floorId: string;
  floorName: string;
  type: string | null;
  area: number | null;
  capacity: number;
  hasBunkBeds: boolean;
  occupants: number;      // số giường đang OCCUPIED — tự tính
  status: 'active' | 'empty' | 'maintenance';
  price: number | null;
  notes: string | null;
  beds: Bed[];
};
```

### 7.2 APIs

| Method | Path | Ghi chú |
|---|---|---|
| GET | `/rooms?page=&size=&keyword=&buildingId=&floorId=&status=` | tìm theo mã phòng |
| POST | `/rooms/searchRequest` (hoặc `/rooms/search`) | body giống query params, dùng khi filter phức tạp |
| GET | `/rooms/{id}` | Chi tiết phòng, gồm danh sách `beds` |
| POST | `/rooms` | Tạo phòng — **BE tự sinh `capacity` giường** với mã `01, 02, 03...`, trạng thái mặc định `available` |
| PUT | `/rooms/{id}` | Cập nhật phòng — nếu tăng `capacity`, BE tự thêm giường mới; nếu giảm, BE chỉ xóa được giường đang trống (`available`/`maintenance`), nếu không đủ giường trống để xóa sẽ trả `409` |
| DELETE | `/rooms/{id}` | Xóa phòng (chỉ khi **không còn giường nào đang có người ở**, nếu không trả `409`) |
| PUT | `/rooms/{roomId}/beds/{bedId}` | Cập nhật trạng thái 1 giường cụ thể |

### 7.3 Tạo/cập nhật phòng — request body

```json
{
  "code": "A101",
  "buildingId": "b1e2c3d4-...",
  "floorId": "f1e2c3d4-...",
  "type": "Phòng 4 người",
  "area": 18,
  "capacity": 4,
  "hasBunkBeds": true,
  "status": "active",
  "price": 1600000,
  "notes": "Ghi chú..."
}
```

Ràng buộc: `code` phải duy nhất (không phân biệt hoa/thường); `floorId` phải thuộc đúng
`buildingId` đã chọn, nếu không BE trả `400`.

### 7.4 Cập nhật giường — request body

```http
PUT /rooms/{roomId}/beds/{bedId}
```

```json
{
  "status": "occupied",
  "studentId": "d2b2a1df-..."
}
```

- `status = occupied` bắt buộc phải kèm `studentId` hợp lệ (BE kiểm tra sinh viên tồn tại).
- `status = available` hoặc `maintenance`: BE tự xóa `studentId` (giải phóng giường), không cần
  gửi `studentId`.
- Response trả về toàn bộ `Room` (đã cập nhật `occupants`, `beds`) để FE refresh UI ngay không
  cần gọi lại `GET /rooms/{id}`.

---

## 8. Quản lý Tài sản (Assets & Maintenance History)

### 8.1 Asset Object

```ts
type Asset = {
  id: string;
  code: string;
  name: string;
  type: string;            // chuỗi tự do, ví dụ "AC", "BED", "FAN"...
  buildingId: string | null;
  buildingName: string | null;
  floorId: string | null;
  floorName: string | null;
  roomId: string | null;
  roomCode: string | null;
  condition: 'good' | 'damaged' | 'maintenance';
  status: 'active' | 'inactive';
  inUseDate: string | null;  // yyyy-MM-dd
  notes: string | null;
  createdBy: string | null;  // username người tạo, tự lấy từ JWT
  createdAt: string;
  updatedBy: string | null;
  updatedAt: string;
};
```

### 8.2 APIs

| Method | Path | Ghi chú |
|---|---|---|
| GET | `/assets?page=&size=&keyword=&buildingId=&floorId=&roomId=&type=&condition=&status=` | tìm theo mã/tên tài sản |
| POST | `/assets/searchRequest` (hoặc `/assets/search`) | body giống query params |
| GET | `/assets/{id}` | Chi tiết tài sản |
| POST | `/assets` | Thêm tài sản mới |
| PUT | `/assets/{id}` | Cập nhật tài sản |
| DELETE | `/assets/{id}` | Xóa tài sản (và toàn bộ lịch sử bảo trì liên quan) |
| GET | `/assets/{id}/maintenance-history` | Lấy lịch sử bảo trì (mới nhất trước) |
| POST | `/assets/{id}/maintenance-history` | Thêm 1 lần bảo trì — BE tự chuyển `condition` tài sản sang `maintenance` |

### 8.3 Request body — tạo/cập nhật tài sản

```json
{
  "code": "TS001",
  "name": "Điều hòa Panasonic",
  "type": "AC",
  "buildingId": "b1e2c3d4-...",
  "floorId": "f1e2c3d4-...",
  "roomId": "r1e2c3d4-...",
  "condition": "good",
  "status": "active",
  "inUseDate": "2023-01-01",
  "notes": "Đã bảo trì lần 1"
}
```

`buildingId` / `floorId` / `roomId` đều **optional** (tài sản dùng chung không thuộc phòng nào
thì để trống), nhưng nếu có `roomId`/`floorId` thì phải cùng thuộc `buildingId` đã chọn, nếu
không BE trả `400`.

### 8.4 Request body — thêm lịch sử bảo trì

```json
{
  "maintenanceDate": "2026-01-01",
  "description": "Bảo trì định kỳ, vệ sinh dàn lạnh",
  "cost": 150000,
  "performedBy": "Nguyễn Văn A"
}
```

### 8.5 Response — lịch sử bảo trì

```json
[
  {
    "id": "m1e2c3d4-...",
    "assetId": "a1e2c3d4-...",
    "maintenanceDate": "2026-01-01",
    "description": "Bảo trì định kỳ, vệ sinh dàn lạnh",
    "cost": 150000,
    "performedBy": "Nguyễn Văn A",
    "createdAt": "2026-01-01T02:00:00Z"
  }
]
```

---

## 9. Ví dụ gọi API (axios/fetch style)

```ts
const BASE_URL = 'http://localhost:8080/api/sdms/v1';

async function createRoom(payload: {
  code: string;
  buildingId: string;
  floorId: string;
  type?: string;
  area?: number;
  capacity: number;
  hasBunkBeds: boolean;
  status?: string;
  price?: number;
  notes?: string;
}) {
  const token = localStorage.getItem('accessToken');
  const response = await fetch(`${BASE_URL}/rooms`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
    },
    body: JSON.stringify(payload),
  });
  if (!response.ok) {
    const error = await response.json();
    throw new Error(error.message);
  }
  return response.json(); // Room, đã kèm beds tự sinh theo capacity
}
```

---

## 10. Lưu ý quan trọng cho FE

1. `floors`, `rooms`, `occupiedRooms`, `occupancyRate` (Building) và `rooms`, `beds`,
   `occupancyRate` (Floor) và `occupants` (Room) đều là số liệu **BE tự tính mỗi lần gọi API** —
   FE không cần tự đếm/tổng hợp lại từ danh sách con.
2. Giường (Bed) **không phải** một entity CRUD độc lập từ FE — số lượng giường được BE tự quản lý
   theo `capacity` của phòng (tạo phòng tự sinh giường, tăng capacity tự thêm giường, giảm
   capacity tự xóa giường trống). FE chỉ thao tác với giường qua
   `PUT /rooms/{roomId}/beds/{bedId}` để gán/giải phóng sinh viên hoặc chuyển bảo trì.
3. Xóa Building/Floor/Room đều có ràng buộc chống xóa khi còn dữ liệu con hoặc còn người ở
   (trả `409 Conflict` kèm `message` giải thích) — FE nên hiển thị `message` đó cho người dùng và
   gợi ý chuyển `status` sang `inactive`/`maintenance` thay vì xóa cứng.
4. `type` của Asset là chuỗi tự do (không phải enum cố định) để FE có thể định nghĩa danh mục
   loại tài sản riêng.
5. Nếu Frontend đang gọi theo route `/api/v1`, hãy đổi hoặc thêm proxy để trỏ đến `/api/sdms/v1`
   (giống lưu ý ở module Student).

---

## 11. Current project status

Backend hiện đã hỗ trợ đầy đủ theo `facilities_api_requirements.md`, cộng thêm một số API bổ
sung để module hoạt động trọn vẹn (tạo/xóa tầng-phòng-tòa, thêm lịch sử bảo trì):

- Buildings: `GET /buildings`, `GET /buildings/{id}`, `POST /buildings`, `PUT /buildings/{id}`,
  `DELETE /buildings/{id}`
- Floors: `GET /floors`, `GET /floors/{id}`, `POST /floors`, `PUT /floors/{id}`,
  `DELETE /floors/{id}`
- Rooms: `GET /rooms`, `POST /rooms/searchRequest` (`/rooms/search`), `GET /rooms/{id}`,
  `POST /rooms`, `PUT /rooms/{id}`, `DELETE /rooms/{id}`, `PUT /rooms/{roomId}/beds/{bedId}`
- Assets: `GET /assets`, `POST /assets/searchRequest` (`/assets/search`), `GET /assets/{id}`,
  `POST /assets`, `PUT /assets/{id}`, `DELETE /assets/{id}`,
  `GET /assets/{id}/maintenance-history`, `POST /assets/{id}/maintenance-history`
