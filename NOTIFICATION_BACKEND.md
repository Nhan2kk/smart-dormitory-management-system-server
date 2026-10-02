# Announcement và Notify

Backend phân biệt hai khái niệm:

- **Announcement (Thông báo):** văn bản chính thức do admin/nhân viên quản lý. Có bản nháp, lịch phát hành, hết hiệu lực, tệp đính kèm và snapshot danh sách người nhận.
- **Notify:** mục trong chuông thông báo của một người dùng. Notify có trạng thái `readAt` và `acknowledgedAt` riêng, có thể được sinh từ Announcement, từ nghiệp vụ hệ thống hoặc được admin/nhân viên tạo trực tiếp.

MongoDB lưu hai collection `announcements` và `notifies`. PostgreSQL vẫn là nguồn dữ liệu tài khoản và vị trí lưu trú. WebSocket chỉ đẩy dữ liệu realtime; client luôn tải lại hộp thư bằng REST khi đăng nhập hoặc kết nối lại.

## Cấu hình

Thêm vào `.env` của backend:

```properties
MONGODB_URI=mongodb://localhost:27017/smart_dormitory_notifications
NOTIFICATION_SCHEDULER_DELAY_MS=30000
```

Có thể thay URI local bằng MongoDB Atlas URI. Không dùng database vector của AI service làm owner cho dữ liệu này.

## Đối tượng nhận

`audience.type` nhận một trong các giá trị:

- `ALL_STUDENTS`: toàn bộ sinh viên đang có tài khoản hoạt động.
- `ALL_STAFF`: admin và nhân viên đang hoạt động.
- `USERS`: `targetIds` là user ID.
- `BUILDINGS`: `targetIds` là building ID.
- `FLOORS`: `targetIds` là floor ID.
- `ROOMS`: `targetIds` là room ID.

Với `ALL_STUDENTS` và `ALL_STAFF`, có thể bỏ trống `targetIds`. Các loại còn lại phải có ít nhất một ID.

Sau khi phát hành Announcement, backend lưu các user ID thực tế vào `resolvedRecipientIds`. Snapshot này không thay đổi nếu sinh viên chuyển phòng sau đó.

## API Announcement

Tất cả API quản lý Announcement chỉ dành cho `ADMIN` hoặc `EMPLOYEE`.

```text
POST /api/sdms/v1/management/announcements/search?page=0&size=20
POST /api/sdms/v1/management/announcements/{id}/detail
POST /api/sdms/v1/management/announcements/{id}/delivery-stats
POST /api/sdms/v1/management/announcements/{id}/deliveries?page=0&size=20
POST /api/sdms/v1/management/announcements/create
POST /api/sdms/v1/management/announcements/{id}/update
POST /api/sdms/v1/management/announcements/{id}/publish
POST /api/sdms/v1/management/announcements/{id}/cancel
```

Ví dụ tạo bản nháp:

```json
{
  "title": "Lịch cắt nước tòa A",
  "content": "Tạm ngưng cấp nước từ 08:00 đến 11:00.",
  "type": "UTILITY_MAINTENANCE",
  "kind": "WARNING",
  "priority": "IMPORTANT",
  "audience": {
    "type": "BUILDINGS",
    "targetIds": ["building-id"]
  },
  "requiresAcknowledgement": true,
  "attachments": [],
  "targetPath": "/notifications",
  "scheduledAt": null,
  "expiresAt": "2026-09-12T04:00:00Z"
}
```

`POST /{id}/publish` phát ngay nếu `scheduledAt` không nằm trong tương lai; nếu nằm trong tương lai, trạng thái chuyển thành `SCHEDULED` và scheduler sẽ phát đúng thời điểm.

## API Notify

Admin và nhân viên có thể tạo Notify trực tiếp:

```text
POST /api/sdms/v1/management/notifications
```

```json
{
  "title": "Yêu cầu đã được tiếp nhận",
  "content": "Nhân viên kỹ thuật đang kiểm tra yêu cầu của bạn.",
  "kind": "INFO",
  "priority": "NORMAL",
  "audience": {
    "type": "USERS",
    "targetIds": ["student-user-id"]
  },
  "requiresAcknowledgement": false,
  "targetPath": "/student/requests/request-id"
}
```

API hộp thư dành cho mọi người dùng đã đăng nhập:

```text
POST /api/sdms/v1/notifications?page=0&size=20
POST /api/sdms/v1/notifications/unread-count
POST /api/sdms/v1/notifications/{id}/read
POST /api/sdms/v1/notifications/read-all
POST /api/sdms/v1/notifications/{id}/acknowledgement
```

Sự cố IoT của sinh viên: `POST /api/sdms/v1/student/iot-incidents/details` với body
`{"id":"incident-id"}`. Backend chỉ trả sự cố nếu sinh viên đã nhận Notify tương ứng.
Announcement ở trạng thái `FAILED` sau 5 lần khôi phục phát hành thất bại; nhân viên có thể thử
phát hành lại từ trang quản lý.

`acknowledge` đồng thời đánh dấu đã đọc. API trả `409` nếu Notify không yêu cầu xác nhận.

## WebSocket/STOMP

Endpoint:

```text
ws://localhost:8080/api/sdms/v1/ws
```

Client gửi access token trong STOMP `CONNECT` header:

```text
Authorization: Bearer <access-token>
```

Sau khi kết nối, subscribe:

```text
/user/queue/notifies
```

Mỗi message có cùng cấu trúc với `NotifyResponse`. ID được tạo ổn định theo nguồn và người nhận, vì vậy frontend nên upsert/deduplicate theo `id` khi Socket reconnect.

## Tích hợp từ module nghiệp vụ

Các module hóa đơn, lưu trú, IoT hoặc AI gọi `NotifyService.createSystemNotify(...)` với một `eventId` ổn định. Cùng một `eventId` và người nhận sẽ tạo cùng Notify ID, giúp thao tác retry không tạo bản ghi trùng trong MongoDB.

Hiện tại việc phát hàng loạt được bulk-upsert theo batch 500 bản ghi. Khi bổ sung Kafka, consumer chỉ cần gọi service này; nên dùng Transactional Outbox ở phía module ghi PostgreSQL để bảo đảm sự kiện không bị mất sau khi transaction nghiệp vụ thành công.

## Lưu ý dữ liệu vị trí hiện tại

Schema `Student` hiện lưu `building`, `floor`, `roomNumber` dưới dạng dữ liệu mô tả, chưa liên kết bằng khóa ngoại với `Building/Floor/Room`. Audience resolver đang ánh xạ ID tòa/tầng/phòng sang các trường này. Khi module hồ sơ lưu trú có quan hệ FK chính thức, chỉ cần thay logic trong `NotificationAudienceResolver`.
