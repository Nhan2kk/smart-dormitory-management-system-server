# Yêu cầu API cho Phân hệ Quản lý Cơ sở vật chất (Facilities)

Dựa trên cấu trúc Frontend hiện tại của các tính năng Quản lý Tòa (`buildings`), Quản lý Tầng (`floors`), Quản lý Phòng (`rooms`), và Quản lý Tài sản (`assets`), dưới đây là danh sách các API và cấu trúc dữ liệu cần thiết để Backend (BE) cung cấp.

---

## 1. Quản lý Tòa (Buildings)

### 1.1 Cấu trúc Dữ liệu (Building Object)
```typescript
{
  "id": "uuid-string",
  "name": "Tòa A",
  "floors": 5,             // Tổng số tầng
  "rooms": 50,             // Tổng số phòng
  "occupiedRooms": 40,     // Số phòng đã có người ở
  "occupancyRate": 80.0,   // Tỷ lệ lấp đầy (%)
  "status": "active",      // Trạng thái: 'active' | 'inactive'
  "baseRoomPrice": 1500000 // Giá phòng cơ bản
}
```

### 1.2 Các APIs Yêu cầu
- **`GET /api/v1/buildings`**: Lấy danh sách tòa (Có thể hỗ trợ phân trang & search theo tên).
- **`GET /api/v1/buildings/{id}`**: Lấy chi tiết một tòa.
- **`POST /api/v1/buildings`**: Thêm mới tòa.
- **`PUT /api/v1/buildings/{id}`**: Cập nhật thông tin tòa.
- **`DELETE /api/v1/buildings/{id}`**: Xóa hoặc vô hiệu hóa tòa.

---

## 2. Quản lý Tầng (Floors)

### 2.1 Cấu trúc Dữ liệu (Floor Object)
```typescript
{
  "id": "uuid-string",
  "name": "Tầng 1",
  "symbol": "T1",
  "buildingId": "building-uuid",
  "buildingName": "Tòa A",
  "rooms": 10,             // Tổng số phòng trên tầng
  "beds": 40,              // Tổng số giường trên tầng
  "occupancyRate": 85.5,   // Tỷ lệ lấp đầy (%)
  "status": "active",      // Trạng thái: 'active' | 'empty' | 'maintenance' | 'disabled'
  "template": "layout-1",  // Layout hiển thị (Mặc định có thể bỏ qua nếu BE không cần)
  "baseRoomPrice": 1500000 // Giá phòng cơ bản áp dụng cho tầng này
}
```

### 2.2 Các APIs Yêu cầu
- **`GET /api/v1/floors`**: Lấy danh sách tầng (Query params: `buildingId`, `status`, `keyword`).
- **`GET /api/v1/floors/{id}`**: Lấy chi tiết tầng.
- **`POST /api/v1/floors`**: Thêm mới tầng.
- **`PUT /api/v1/floors/{id}`**: Cập nhật thông tin tầng.
- **`DELETE /api/v1/floors/{id}`**: Xóa hoặc vô hiệu hóa tầng.

---

## 3. Quản lý Phòng (Rooms)

### 3.1 Cấu trúc Dữ liệu (Room & Bed Objects)
**Room:**
```typescript
{
  "id": "uuid-string",
  "code": "A101",
  "buildingId": "building-uuid",
  "buildingName": "Tòa A",
  "floorId": "floor-uuid",
  "floorName": "Tầng 1",
  "type": "Phòng 4 người", 
  "area": 18,              // Diện tích (m2)
  "capacity": 4,           // Số chỗ (giường) tối đa
  "hasBunkBeds": true,     // Có phải giường tầng không
  "occupants": 3,          // Số người đang ở
  "status": "active",      // Trạng thái: 'active' | 'empty' | 'maintenance'
  "price": 1600000,        // Giá thuê phòng thực tế
  "notes": "Ghi chú...",
  "beds": [                // Danh sách giường thuộc phòng này
    {
      "id": "bed-uuid",
      "code": "01",
      "status": "occupied", // 'available' | 'occupied' | 'maintenance'
      "studentName": "Nguyễn Văn A" // Null nếu trống
    }
  ]
}
```

### 3.2 Các APIs Yêu cầu
- **`POST /api/v1/rooms/searchRequest`** (hoặc `GET` với query params): Tìm kiếm và phân trang danh sách phòng.
  - *Payload/Query filters:* `buildingId`, `floorId`, `status`, `keyword` (mã phòng).
- **`GET /api/v1/rooms/{id}`**: Lấy chi tiết phòng (Bao gồm danh sách giường bên trong).
- **`POST /api/v1/rooms`**: Tạo phòng mới (BE có thể tự động tạo ra số lượng giường tương ứng với `capacity`).
- **`PUT /api/v1/rooms/{id}`**: Cập nhật phòng.
- **`DELETE /api/v1/rooms/{id}`**: Xóa phòng.
- **`PUT /api/v1/rooms/{roomId}/beds/{bedId}`**: Cập nhật trạng thái một giường cụ thể (Bảo trì, đổi chỗ,...).

---

## 4. Quản lý Tài sản (Assets & Bed Assets)

Đặc thù FE thiết kế Tài sản (Asset) như một lớp bao trùm, và Giường (Bed) được xem như một loại tài sản đặc biệt kế thừa từ Asset.

### 4.1 Cấu trúc Dữ liệu (Asset Object)
```typescript
{
  "id": "uuid-string",
  "code": "TS001",
  "name": "Điều hòa Panasonic",
  "type": "AC",            // Loại tài sản
  "buildingId": "building-uuid",
  "buildingName": "Tòa A",
  "floorId": "floor-uuid",
  "floorName": "Tầng 1",
  "roomId": "room-uuid",
  "roomCode": "A101",
  "condition": "good",     // Tình trạng: 'good' | 'damaged' | 'maintenance'
  "status": "active",      // Trạng thái: 'active' | 'inactive'
  "inUseDate": "2023-01-01T00:00:00Z",
  "notes": "Đã bảo trì lần 1",
  "createdBy": "admin",
  "createdAt": "2023-01-01T00:00:00Z",
  "updatedBy": "admin",
  "updatedAt": "2023-06-01T00:00:00Z"
}
```

### 4.2 Các APIs Yêu cầu
- **`POST /api/v1/assets/searchRequest`** (hoặc `GET` với query params): Lấy danh sách tài sản (Phân trang).
  - *Filters:* `roomId`, `buildingId`, `type`, `condition`, `status`, `keyword`.
- **`GET /api/v1/assets/{id}`**: Lấy chi tiết tài sản (Bao gồm lịch sử bảo trì nếu có).
- **`POST /api/v1/assets`**: Thêm tài sản mới vào một phòng.
- **`PUT /api/v1/assets/{id}`**: Cập nhật tài sản (Đổi tình trạng sang hư hỏng, bảo trì,...).
- **`DELETE /api/v1/assets/{id}`**: Xóa / thanh lý tài sản.
- **`GET /api/v1/assets/{id}/maintenance-history`**: Lấy lịch sử bảo trì của một tài sản.

*(Lưu ý: Đối với thực thể Giường (Bed), BE có thể gộp chung vào Asset type hoặc tách làm một entity riêng tùy kiến trúc, nhưng khi trả dữ liệu cần đáp ứng đủ các field mà Room yêu cầu hiển thị (Mã giường, Sinh viên đang thuê, Trạng thái).*
