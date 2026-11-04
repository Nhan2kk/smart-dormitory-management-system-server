# Tích hợp chat sinh viên ↔ ban quản lý

Ngày cập nhật: 04/11/2026. API dùng cùng base URL, Bearer access token và JSON như các module hiện có. Mọi endpoint bên dưới dùng **POST**. Không gửi nội dung chat qua WebSocket.

## Quyền và dữ liệu

- Sinh viên: `STUDENT` + `tin_nhan.su_dung`, chỉ truy cập cuộc trò chuyện của chính mình; bỏ qua mọi `studentId`/`conversationId` do client tự gửi trên API sinh viên.
- Hộp thư: `ADMIN` hoặc `EMPLOYEE` có `tin_nhan.xem`. Trả lời/nhận/chuyển/đóng/mở/ghi chú cần cả quyền xem và `tin_nhan.tra_loi`.
- Thống kê: `ADMIN` hoặc nhân viên có `bao_cao.xem`. Sửa cài đặt/mẫu trả lời: chỉ `ADMIN`.
- Nhân viên không được tự cấp quyền chat. Admin cấp quyền vai trò rồi quyền riêng theo cơ chế RBAC hiện có. Khởi tạo quyền sử dụng cho sinh viên ở cài đặt cũ được thực hiện một lần bằng marker `RBAC_STUDENT_CHAT_V1`.
- Mọi API kiểm tra lại người dùng ACTIVE và quyền hiệu lực từ DB. Tòa chỉ là bộ lọc; sinh viên chưa có phòng vẫn sử dụng được.
- MongoDB: `chat_conversations`, `chat_messages`, `chat_settings`, `chat_quick_replies`. Không thêm bảng PostgreSQL. Cần giữ cấu hình tạo Mongo index đang có để bảo đảm unique `studentId` và `(conversationId, clientMessageId)`.

## Hợp đồng chung

`ChatConversationResponse`: `id`, `studentId`, `studentCode`, `studentName`, `buildingId?`, `buildingName?`, `roomCode?`, `assignedEmployeeId?`, `assignedEmployeeName?`, `status: OPEN|CLOSED`, `lastMessagePreview`, `lastMessageAt?`, `lastSenderRole?`, `unreadByStudent`, `unreadByStaff`, `studentLastReadAt?`, `staffLastReadAt?`, `waitingSince?`, `lastStudentMessageAt?`, `lastStaffMessageAt?`, `firstResponseAt?`, `rating?`, `ratingComment?`, `closedAt?`, `closeReason?`, `createdAt`.

`ChatMessageResponse`: `id`, `conversationId`, `senderId`, `senderRole: STUDENT|STAFF`, `senderName`, `type: TEXT|IMAGE|FILE|SYSTEM|NOTE`, `content`, `attachments[]`, `linkedRequestId?`, `clientMessageId`, `createdAt`.

`attachments[]`: `{id, url, publicId, fileName, contentType, size}`. Timestamp là ISO-8601 UTC. Client hiển thị theo ngôn ngữ, múi giờ cấu hình.

### Đính kèm và gửi lại

1. Upload bằng `POST /attachments` multipart field `file`, hoặc `/attachments/batch` field `files` (API hiện có).
2. Truyền **`attachmentIds: string[]`** vào API gửi chat. Backend lấy tên/URL/MIME/kích thước từ bản ghi upload, kiểm tra uploader là người gửi. Không chấp nhận URL/publicId do client tự khai.
3. Tối đa 5 tệp khác nhau/tin. JPEG, PNG, WEBP tối đa 5MiB; PDF/DOCX tối đa 10MiB. Tin không có tệp phải có nội dung sau trim; tối đa 2000 ký tự.
4. Sinh một UUID `clientMessageId` cho mỗi lần gửi mới. Retry giữ **nguyên UUID và attachmentIds**. Tin đã lưu được trả lại, không tăng unread hay phát realtime lần nữa.
5. Server lưu trước khi đẩy realtime. Client hợp nhất echo/REST/tin optimistic theo `clientMessageId`, hiển thị đang gửi/thất bại/gửi lại; không tạo tin thứ hai khi timeout.

## API sinh viên

Prefix `/student/chat`:

| Đường dẫn | Body | Kết quả |
|---|---|---|
| `/conversation` | `{}` | Lấy/tạo `ChatConversationResponse` |
| `/messages/search` | `{before?, beforeId?, size?:30}` | `{items: ChatMessageResponse[], hasMore}`; mới nhất trước; không có NOTE |
| `/messages/send` | `{clientMessageId, content?, attachmentIds?:[]}` | `ChatMessageResponse`; tự mở lại nếu CLOSED |
| `/read` | `{}` | `{unreadCount:0}`; cập nhật `studentLastReadAt` |
| `/unread-count` | `{}` | `{unreadCount}`; tổng tin staff chưa đọc |
| `/info` | `{}` | `{greeting, emergencyHotline, emergencyNote, isWorkingHours, nextOpenAt, timezone, workingHours[]}` |
| `/rate` | `{rating:1..5, comment?}` | Conversation; chỉ sau khi đóng, một lần/phiên |

Tải trang cũ dùng **cả `before` và `beforeId` từ tin cũ nhất** để không mất tin có cùng thời điểm. Client hiển thị danh sách tăng dần. Trạng thái Đã xem của tin sinh viên được suy ra từ `staffLastReadAt >= createdAt`.

## API quản lý

Prefix `/management/chat`:

| Đường dẫn | Body | Kết quả/quyền |
|---|---|---|
| `/conversations/search` | `{keyword?, buildingId?, noRoomOnly?, myBuildingsOnly?, status?, scope?:ALL|MINE|UNASSIGNED, unreadOnly?, page?:0, size?:30}` | PageResponse `{content,page,size,totalElements,totalPages,first,last}`; xem |
| `/conversations/detail` | `{id}` | `{conversation, student: StudentContext}`; xem |
| `/messages/search` | `{conversationId,before?,beforeId?,size?:30}` | `{items,hasMore}`; có NOTE; xem |
| `/messages/send` | `{conversationId,clientMessageId,content?,attachmentIds?:[],confirmOtherAssignee?:false}` | Message; trả lời; tự nhận nếu chưa ai nhận |
| `/notes/send` | `{conversationId,clientMessageId,content}` | NOTE, không tệp; trả lời; không đổi preview/unread |
| `/conversations/assign` | `{id,employeeId?}` | Conversation; trống = tự nhận; không chiếm cuộc đã được nhận |
| `/conversations/transfer` | `{id,employeeId,note?}` | Conversation; người nhận phải còn quyền xem + trả lời; note lưu nội bộ |
| `/conversations/close` | `{id}` | Conversation CLOSED, lý do RESOLVED |
| `/conversations/reopen` | `{id}` | Conversation OPEN, reset phân công/KPI/đánh giá cho phiên mới |
| `/conversations/read` | `{id}` | `{unreadCount:0}`; cập nhật `staffLastReadAt` |
| `/unread-count` | `{}` | Số **hội thoại** có tin chưa đọc; xem |
| `/employees/search` | `{}` | `[{id,name}]` nhân viên/admin có thể nhận xử lý; xem |
| `/buildings/search` | `{}` | `[{id,name}]` danh mục lọc tòa; xem |
| `/student-context` | `{conversationId}` | StudentContext; xem, các khối bị lọc theo quyền |
| `/conversations/create-maintenance-request` | `{id,title,description,attachmentMessageIds:[]}` | `{requestId}`; trả lời + `bao_tri.xu_ly`; yêu cầu SV có phòng |
| `/quick-replies/search` | `{keyword?,includeInactive?:false}` | `[{id,title,shortcut,content,active,sortOrder}]`; xem; includeInactive chỉ ADMIN |
| `/quick-replies/save` | `{id?,title,shortcut,content,active,sortOrder}` | Mẫu; ADMIN; shortcut dạng `/dongtien` |
| `/quick-replies/delete` | `{id}` | Body rỗng; ADMIN |
| `/settings/detail` | `{}` | Settings; xem |
| `/settings/save` | Settings | Settings; ADMIN |
| `/stats` | `{from,to}` | `{conversations,closed,waiting,firstResponseMinutes?,resolutionMinutes?,averageRating?,ratingCount}`; ADMIN/`bao_cao.xem`; tối đa 366 ngày |

`StudentContext`: `{studentCode,studentName,phone?,roomCode?,buildingName?,registration?:{id,title,status},outstandingAmount?,maintenanceRequests?:[{id,title,status}]}`. SĐT cần `sinh_vien.xem`, đơn đăng ký cần `dang_ky.xem`, công nợ cần `hoa_don.xem`, bảo trì cần `bao_tri.xem`. `null` nghĩa là không có dữ liệu hoặc người gọi không có quyền xem khối đó. Không trả entity JPA.

Settings: `{workingHours:[{dayOfWeek:1..7,start:"07:30",end:"11:30"}],timezone,greeting,offHoursMessage,emergencyHotline,emergencyNote,slowResponseMinutes,autoCloseHours}`. Mỗi ca kết thúc sau bắt đầu; không được chồng nhau trong cùng ngày. `{nextOpenAt}` trong tin ngoài giờ được thay bằng giờ mở ca kế tiếp. Mặc định T2–T7 07:30–11:30, 13:30–17:00 tại `Asia/Ho_Chi_Minh`. Hotline mặc định rỗng để admin nhập số thật; không dùng số giả.

## WebSocket và thông báo

Kết nối STOMP `/ws`, header `Authorization: Bearer ...`, subscribe **`/user/queue/chat`**. Frame SEND từ client tiếp tục bị cấm.

```json
{
  "event": "MESSAGE_CREATED",
  "conversationId": "...",
  "message": {"id":"...","clientMessageId":"...","type":"TEXT"},
  "conversation": {"id":"...","unreadByStudent":1,"unreadByStaff":0}
}
```

Sự kiện: `MESSAGE_CREATED`, `CONVERSATION_UPDATED`, `CONVERSATION_READ`. NOTE chỉ gửi phía quản lý. Mọi payload phía sinh viên được kiểm soát trên backend. Danh sách nhân viên được tính lại theo quyền hiệu lực khi phát sự kiện nên tài khoản bị khóa/thu hồi quyền ngừng nhận ngay.

Sau reconnect hoặc foreground: tải snapshot lịch sử/conversation và unread từ API. Chỉ gọi read khi khung chat đang hiển thị, ứng dụng active. Đừng gọi read lần nữa khi nhận `CONVERSATION_READ` để tránh vòng lặp.

Nhân viên trả lời khi SV không có phiên STOMP → một Notify `kind: CHAT`, `sourceType: SYSTEM`, `sourceId: CHAT:<conversationId>`, `targetPath: /chat`; các trả lời tiếp theo cập nhật cùng thông báo, không spam. Web ánh xạ `/chat` sang `/student?supportChat=1` để mở popup, mobile ánh xạ sang route `/chat`.

## Lỗi và vận hành

- `400`: nội dung/tệp/UUID/cursor/phân trang/giờ làm việc không hợp lệ.
- `401`: chưa đăng nhập hoặc tài khoản hết hiệu lực.
- `403`: thiếu quyền, sai role, dùng tệp của người khác.
- `404`: hội thoại không tồn tại hoặc sinh viên truy cập hội thoại không thuộc mình.
- `409`: cuộc đã có người nhận, trả lời xen mà chưa xác nhận, trả lời khi CLOSED, đánh giá sai thời điểm, chưa có phòng để tạo bảo trì.
- `429`, code `CHAT_RATE_LIMIT`: vượt `app.chat.messages-per-minute` (mặc định 20/phút/người, dùng bộ đếm Redis).
- `503`: Redis không thể kiểm tra hạn mức, không bỏ qua kiểm soát tần suất.

Job tự đóng chạy mỗi 5 phút (`app.chat.auto-close-check-ms`), chỉ đóng cuộc OPEN đã được nhân viên trả lời, không còn tin sinh viên đang chờ, quá `autoCloseHours`. Kiểm tra lại sau khi lấy khóa để tránh đóng đồng thời lúc sinh viên nhắn.

Triển khai hiện tại dành cho **một instance backend**, tương ứng SimpleBroker hiện có. Khóa theo conversation giữ thứ tự gửi/đọc/claim/đóng trong instance; unread dùng Mongo `$inc/$set`, tạo cuộc dùng upsert unique, gửi trùng bắt DuplicateKeyException. Khi scale cần broker relay và cơ chế đồng bộ nhiều instance. Không xóa/sửa tin; đánh giá và KPI ở thống kê phản ánh phiên hiện tại của từng cuộc trong khoảng ngày tạo cuộc.

## Kiểm tra

- BE: `.\mvnw.cmd -DskipTests compile`, `.\mvnw.cmd "-Dtest=Chat*Test" test`. Test mock repository/Mongo, không khởi động Spring hay đọc `.env` để kết nối database thật.
- Web: `npm run build`, `npm run lint`, `npm test`.
- Mobile: `npm run typecheck`, `npm run lint`, `npm run test:chat`.
- Collection và kịch bản demo: `postman/chat/README.md`. Kiểm thử giao diện trực tiếp/hai thiết bị cần môi trường test riêng có MongoDB/PostgreSQL/Redis/Cloudinary và tài khoản mẫu có quyền.
