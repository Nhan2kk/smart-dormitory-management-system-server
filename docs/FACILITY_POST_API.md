# API cơ sở vật chất

Các endpoint bên dưới dùng `POST`, `Content-Type: application/json` và JWT như trước. Khi gọi API, gửi dữ liệu trong request body, không dùng path parameter hoặc query string.

| Tài nguyên | Danh sách / lọc / sort | Chi tiết | Tạo | Cập nhật | Xóa |
| --- | --- | --- | --- | --- | --- |
| Tòa nhà | `/management/buildings/searchRequest` | `/management/buildings/detail` | `/management/buildings` | `/management/buildings/update` | `/management/buildings/delete` |
| Tầng | `/management/floors/searchRequest` | `/management/floors/detail` | `/management/floors` | `/management/floors/update` | `/management/floors/delete` |
| Phòng | `/management/rooms/searchRequest` | `/management/rooms/detail` | `/management/rooms` | `/management/rooms/update` | `/management/rooms/delete` |
| Tài sản | `/management/assets/searchRequest` | `/management/assets/detail` | `/management/assets` | `/management/assets/update` | `/management/assets/delete` |

Body tìm kiếm luôn có `page` (bắt đầu từ 0) và `size` (1–100). Có thể thêm `keyword`, `status`, `sortBy`, `sortDirection` (`asc` hoặc `desc`) và các bộ lọc tương ứng: `buildingId` cho tầng; `buildingId`, `floorId` cho phòng; `buildingId`, `floorId`, `roomId`, `type`, `condition` cho tài sản. Ví dụ:

```json
{"page":0,"size":10,"keyword":"A","sortBy":"name","sortDirection":"asc"}
```

Body chi tiết và xóa: `{"id":"..."}`. Body tạo là dữ liệu tài nguyên như trước. Body cập nhật gồm ID và **toàn bộ dữ liệu bắt buộc** của tài nguyên:

```json
{"id":"...","data":{"name":"Tòa A","baseRoomPrice":1000000,"status":"active"}}
```

Các thao tác bổ sung:

| Endpoint POST | Body |
| --- | --- |
| `/management/rooms/beds/update` | `{"roomId":"...","bedId":"...","status":"available","studentId":null}` |
| `/management/assets/maintenance-history/searchRequest` | `{"id":"asset-id"}` |
| `/management/assets/maintenance-history/create` | `{"id":"asset-id","data":{"maintenanceDate":"2026-09-30","description":"Kiểm tra"}}` |

Sinh viên xem danh sách qua `POST /student/facilities/buildings/searchRequest`, `/student/facilities/floors/searchRequest`, `/student/facilities/rooms/searchRequest`, với cùng body tìm kiếm. Màn chuyển phòng gửi thêm `"forTransfer":true` cho `buildings` và `rooms`: server chỉ trả tòa/phòng thuộc tầng không phân khu hoặc hợp giới tính của sinh viên đang đăng nhập.
