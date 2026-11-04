# Kế hoạch triển khai chức năng nhắn tin Sinh viên ↔ Nhân viên

Ngày lập: 2026-11-04 · Phạm vi: BE (`smart-dormitory-management-system-server`), Web quản lý (`smart-dormitory-management-system`), Mobile sinh viên (`smart-dormitory-management-system-mobile`).

## Trạng thái triển khai — cập nhật 04/11/2026

- Đã triển khai mã nguồn P1–P7 trên cả ba repo: Mongo/REST/RBAC/STOMP, giờ làm việc, Notify offline, tự đóng, inbox quản lý, launcher sinh viên web/mobile, đính kèm, đánh giá, ngữ cảnh SV, liên kết bảo trì, thống kê, cài đặt/mẫu trả lời và bản dịch vi/en.
- Kiểm tra tự động: backend compile và 46 unit test cô lập thành công; web build/lint và 50 test thành công; mobile typecheck/lint và 3 test chat thành công. Các unit test dùng mock, không chạy Spring context hoặc kết nối database thật; index unique được kiểm tra qua metadata khai báo, chưa xác minh trên MongoDB chạy thật.
- Tài liệu: `FE_SUPPORT_CHAT_INTEGRATION.md`; bộ Postman, mẫu trả lời demo và hướng dẫn chạy mục 13 tại `postman/chat/README.md`.
- **Chưa xác minh demo trực tiếp mục 13/hai thiết bị/ảnh giao diện**: quyền điều khiển trình duyệt đang tắt trong Work settings, chưa chạy ứng dụng với môi trường test riêng. Không đánh dấu các điều kiện kiểm thử trực tiếp này là đã đạt. Hotline thực tế cần ADMIN cấu hình; mặc định để trống.

Điểm khác thiết kế ban đầu và lý do:

1. Gửi tệp bằng `attachmentIds` từ API upload hiện có thay vì tin URL/MIME/kích thước do client khai. Backend kiểm tra chủ sở hữu và metadata thật rồi tạo snapshot attachment.
2. Lịch sử bổ sung `beforeId` cùng `before` để phân trang không bỏ sót tin có cùng millisecond.
3. Không cache người nhận trong Redis: tính lại quyền từ DB khi phát realtime, bảo đảm thu hồi quyền/khóa tài khoản có hiệu lực ngay. Redis vẫn kiểm soát tần suất gửi.
4. DTO gom thành các record nghiệp vụ trong `ChatDtos`; không trả Mongo document/JPA entity trực tiếp. Danh mục tòa và nhân viên có endpoint `/buildings/search`, `/employees/search` phục vụ lọc/chuyển người xử lý.
5. Dùng khóa theo hội thoại trong một instance cùng cập nhật Mongo nguyên tử; phù hợp SimpleBroker hiện có. Scale nhiều instance cần bổ sung đồng bộ phân tán/broker relay như mục 12.
6. Nút AI web dùng màu semantic đặc theo `PROJECT_RULES.md` (không gradient); vẫn phân biệt icon Sparkles/Headset. Mobile bổ sung hai dependency Expo SDK 58: `expo-document-picker`, `expo-crypto`.
7. Thống kê tính KPI/đánh giá phiên hiện tại của mỗi hội thoại trong khoảng ngày tạo cuộc; chưa lưu riêng lịch sử KPI từng phiên đóng/mở.
8. Bổ sung starter test, cấu hình Surefire chạy classpath trực tiếp khi Maven cache và repo khác ổ Windows, Mockito subclass/reflection để unit test không cần agent attach.

## 1. Mục tiêu và phạm vi

- Sinh viên nhắn tin trực tiếp với **ban quản lý ký túc xá** (nhân viên phụ trách tòa của sinh viên) để hỏi đáp, báo việc nhanh.
- **Nhân viên được phân quyền** có **hộp thư hỗ trợ**: thấy các cuộc trò chuyện, nhận xử lý, trả lời, đóng cuộc trò chuyện. Đa số tin do nhân viên trả lời.
- **ADMIN** luôn nhận được mọi tin và cũng trả lời được như nhân viên.
- Sinh viên **chưa có phòng** vẫn nhắn được (hỏi đăng ký, thanh toán, nhận phòng…).
- Tin nhắn hiển thị realtime qua WebSocket STOMP đang có; có số tin chưa đọc, đã xem, gửi kèm ảnh/tệp.

**Ngoài phạm vi (giai đoạn này):** chat nhóm, sinh viên nhắn sinh viên, gọi thoại/video, thu hồi/sửa tin nhắn, push notification FCM/APNs (để pha mở rộng).

## 2. Quyết định thiết kế

| Vấn đề | Quyết định | Lý do |
|---|---|---|
| Nơi lưu dữ liệu | **Chỉ MongoDB**, 4 collection mới (hội thoại, tin nhắn, mẫu trả lời, cài đặt). **Không thêm bảng PostgreSQL.** | Tin nhắn ghi nhiều, đọc theo dòng thời gian, không cần join; giống `notifies`/`announcements` đang ở Mongo. Người dùng, sinh viên, nhân viên, `employee_buildings` đã có ở Postgres — chỉ tham chiếu bằng id. |
| Mô hình hội thoại | **1 sinh viên ↔ ban quản lý KTX** (không ghép cứng 1–1 với một nhân viên) | Nhân viên nghỉ/đổi ca không làm rơi tin; mọi người có quyền đều thấy; có `assignedEmployeeId` để biết ai đang xử lý. |
| Ai được xem/trả lời | **Theo quyền**, không theo tòa: nhân viên có `tin_nhan.xem` thấy **tất cả** cuộc trò chuyện, có `tin_nhan.tra_loi` thì trả lời được; ADMIN luôn có cả hai | Giống `Employee.buildings` hiện tại: tòa phụ trách *chỉ dùng để phân công/lọc, không giới hạn quyền truy cập*. |
| Số cuộc trò chuyện | Mỗi sinh viên **một** cuộc trò chuyện (đóng thì mở lại khi sinh viên nhắn tiếp) | Đơn giản, lịch sử liền mạch. |
| Kênh gửi tin | **REST `POST`**, server lưu rồi đẩy qua WebSocket | `WebSocketConfig` đang chặn frame `SEND` từ client — giữ nguyên; tái dùng xác thực, phân quyền, rate limit, validation của REST. |
| Kênh nhận realtime | `/user/queue/chat` (kênh riêng từng người) | Đồng nhất với `/user/queue/notifies`. |
| Xác định sinh viên | Lấy từ access token, **không tin `studentId` từ client** | Theo `PROJECT_RULES.md` mục 2. |
| Tòa của sinh viên | Lấy từ hồ sơ cư trú đang hiệu lực (giường → phòng → tầng → tòa); chỉ để **lọc và gợi ý phân công** | Sinh viên chưa có phòng → `buildingId = null`, hiển thị nhãn "Chưa có phòng"; vẫn được mọi nhân viên có quyền và ADMIN thấy, trả lời như bình thường. Khi được xếp phòng thì cập nhật `buildingId`, giữ nguyên lịch sử. |

## 2A. Luồng nghiệp vụ thực tế

Chat này mô phỏng cách một bộ phận hỗ trợ thật làm việc (giống Zalo OA / tổng đài CSKH), không chỉ là "hai người nhắn qua lại".

### 2A.1. Phía sinh viên

1. Mở "Nhắn ban quản lý" → thấy **lời chào + giờ làm việc** và dòng **hotline khẩn cấp** cố định ở đầu khung chat ("Cháy nổ, mất điện cả tầng, cấp cứu: gọi 0xxx — không nhắn tin"). Chat không phải kênh khẩn cấp.
2. Gửi tin → thấy trạng thái **Đang gửi → Đã gửi → Đã xem** (đã xem = có nhân viên mở cuộc trò chuyện).
3. **Ngoài giờ làm việc**: hệ thống tự gửi 1 tin SYSTEM "Ban quản lý đã nhận tin, sẽ phản hồi vào [giờ mở ca kế tiếp]". Chỉ gửi 1 lần mỗi khoảng ngoài giờ, không gửi lại mỗi tin.
4. Khi có nhân viên nhận xử lý → tin SYSTEM "Nhân viên **Nguyễn Văn A** đang hỗ trợ bạn" (chỉ hiện tên, không hiện SĐT/email cá nhân của nhân viên).
5. Nhân viên trả lời khi SV không mở app → SV nhận **thông báo** (Notify trong app ngay, push điện thoại ở pha mở rộng).
6. Cuộc trò chuyện được đóng → SV thấy "Đã giải quyết" + **đánh giá 1–5 sao** (không bắt buộc). SV nhắn tiếp thì tự mở lại.
7. SV **không sửa/xóa** tin đã gửi (lưu vết, tránh tranh chấp).

### 2A.2. Phía nhân viên

1. Inbox sắp xếp: **chưa nhận & chờ lâu nhất lên đầu**, hiện thời gian chờ ("chờ 25 phút"), tô màu khi quá ngưỡng (ví dụ > 30 phút trong giờ làm việc).
2. **Nhận xử lý (claim)** trước khi trả lời. Nếu đã có người khác nhận, ô nhập hiện cảnh báo "Trần Thị B đang xử lý" — vẫn gửi được nhưng phải xác nhận → tránh 2 người trả lời 2 kiểu.
3. **Chuyển người xử lý** khi hết ca hoặc sai chuyên môn (kèm ghi chú lý do).
4. **Ghi chú nội bộ** (tin loại NOTE): chỉ nhân viên/ADMIN thấy, SV không bao giờ nhận được — dùng để bàn giao ("đã gọi SV, hẹn 15h sửa").
5. **Mẫu trả lời nhanh**: gõ `/` để chọn câu mẫu (giờ mở cửa, cách đóng tiền, thủ tục trả phòng…). ADMIN quản lý danh sách mẫu.
6. **Bảng thông tin SV** bên phải: mã SV, phòng/tòa (hoặc "Chưa có phòng"), trạng thái đơn đăng ký, công nợ, yêu cầu bảo trì đang mở → trả lời không cần mở trang khác.
7. **Tạo yêu cầu bảo trì từ chat**: SV báo "vòi nước hỏng" → nhân viên bấm "Tạo yêu cầu bảo trì", form điền sẵn phòng + nội dung + ảnh trong chat → lưu `SupportMaintenanceRequest` (Postgres, bảng đã có) và gắn `linkedRequestId` vào tin SYSTEM. Chat không thay thế quy trình bảo trì.
8. **Đóng** khi xong. Tự đóng nếu nhân viên đã trả lời mà SV im lặng **48 giờ** (tác vụ `@Scheduled`).
9. Không xóa tin; nếu gửi nhầm, gửi tin đính chính.

### 2A.3. Quy tắc vận hành

| Quy tắc | Giá trị đề xuất | Lưu ở đâu |
|---|---|---|
| Giờ làm việc | T2–T7, 07:30–11:30, 13:30–17:00 (`Asia/Ho_Chi_Minh`) | `chat_settings` (ADMIN sửa) |
| Hotline khẩn cấp, lời chào, tin ngoài giờ | Văn bản do ADMIN nhập | `chat_settings` |
| Ngưỡng cảnh báo chờ lâu | 30 phút trong giờ làm việc | `chat_settings` |
| Tự đóng khi SV không phản hồi | 48 giờ | `chat_settings` |
| Giới hạn gửi | 20 tin/phút/người; tối đa 5 tệp/tin | cấu hình ứng dụng |
| Chỉ số theo dõi | Thời gian phản hồi đầu tiên, thời gian giải quyết, điểm đánh giá | tính từ `firstResponseAt`, `closedAt`, `rating` |

### 2A.4. Những thứ cố ý **không** làm (để giữ thực tế với phạm vi khóa luận)

- Không có "đang nhập…" (typing): cần mở frame `SEND` từ client, tốn tài nguyên, lợi ích thấp.
- Không có chatbot tự trả lời trong khung này; trợ lý AI (`chat-ai`) vẫn là tính năng riêng. Có thể thêm nút "Hỏi trợ lý AI trước" ở màn chat.
- **Chỉ nhắn tin** (văn bản, ảnh, tệp). Không gọi thoại, không gọi video, không nút gọi điện trong app, không chat nhóm.

## 3. Thiết kế dữ liệu (MongoDB)

### 3.1. Collection `chat_conversations`

```text
id                  String (ObjectId)
studentId           String   // users.id của sinh viên
studentCode         String   // snapshot để tìm kiếm/hiển thị
studentName         String
buildingId          String?  // null = chưa có phòng (nhãn "Chưa có phòng", vẫn hiện cho mọi nhân viên có quyền)
buildingName        String?
roomCode            String?
assignedEmployeeId  String?  // nhân viên đang nhận xử lý
assignedEmployeeName String?
status              OPEN | CLOSED
lastMessagePreview  String   // ≤ 120 ký tự
lastMessageAt       Instant
lastSenderRole      STUDENT | STAFF
unreadByStudent     int      // số tin nhân viên gửi mà SV chưa đọc
unreadByStaff       int      // số tin SV gửi mà phía quản lý chưa đọc
studentLastReadAt   Instant?
staffLastReadAt     Instant?
waitingSince        Instant? // tin SV đầu tiên chưa được trả lời; null khi NV đã trả lời → sắp xếp "chờ lâu nhất"
lastStudentMessageAt Instant?
lastStaffMessageAt  Instant?
firstResponseAt     Instant? // lần NV trả lời đầu tiên của phiên hiện tại (KPI)
offHoursNoticeSentAt Instant? // chống gửi lặp tin ngoài giờ
rating              int?     // 1–5, sau khi đóng
ratingComment       String?
closedAt, closedById, closeReason: RESOLVED | AUTO_INACTIVE
createdAt, updatedAt

Index:
  { studentId: 1 } unique
  { buildingId: 1, status: 1, lastMessageAt: -1 }   // inbox nhân viên
  { assignedEmployeeId: 1, lastMessageAt: -1 }      // "của tôi"
  { status: 1, unreadByStaff: 1 }                   // đếm chưa đọc
```

### 3.2. Collection `chat_messages`

```text
id               String
conversationId   String
senderId         String
senderRole       STUDENT | STAFF
senderName       String
type             TEXT | IMAGE | FILE | SYSTEM | NOTE
                 // SYSTEM: "Nhân viên A đang hỗ trợ bạn", "Đã đóng", tin ngoài giờ, "Đã tạo yêu cầu bảo trì #123"
                 // NOTE: ghi chú nội bộ — KHÔNG BAO GIỜ trả cho API/realtime phía sinh viên
linkedRequestId  String?  // id SupportMaintenanceRequest (Postgres) nếu tạo từ chat
content          String   // ≤ 2000 ký tự, đã trim
attachments[]    { url, publicId, fileName, contentType, size }  // Cloudinary, tái dùng AttachmentRequest
clientMessageId  String   // UUID do client sinh, chống gửi trùng khi retry
createdAt        Instant

Index:
  { conversationId: 1, createdAt: -1 }                 // tải lịch sử
  { conversationId: 1, clientMessageId: 1 } unique     // idempotency
```

> "Đã xem" tính bằng `studentLastReadAt` / `staffLastReadAt` trên conversation, không cập nhật từng tin → ít ghi DB.

### 3.3. Collection `chat_quick_replies`

```text
id, title ("Giờ đóng tiền"), shortcut ("/dongtien"), content, active, sortOrder,
createdById, updatedAt
```

### 3.4. Collection `chat_settings` (1 document duy nhất)

```text
id = "default", workingHours[] { dayOfWeek, start, end }, timezone,
greeting, offHoursMessage, emergencyHotline, emergencyNote,
slowResponseMinutes (30), autoCloseHours (48), updatedById, updatedAt
```

> Vẫn **không cần bảng PostgreSQL mới**: liên kết sang Postgres chỉ qua id (`studentId`, `employeeId`, `buildingId`, `linkedRequestId`).

### 3.5. Enum mới (BE)

`ChatConversationStatus { OPEN, CLOSED }`, `ChatSenderRole { STUDENT, STAFF }`, `ChatMessageType { TEXT, IMAGE, FILE, SYSTEM, NOTE }`, `ChatCloseReason { RESOLVED, AUTO_INACTIVE }`.

## 4. Phân quyền

Thêm vào `PermissionCodes` + `PermissionCatalog`:

| Mã | Ý nghĩa | Gán mặc định |
|---|---|---|
| `tin_nhan.su_dung` | Sinh viên dùng chat với ban quản lý | Role STUDENT (cả khi chưa có phòng) |
| `tin_nhan.xem` | Xem hộp thư hỗ trợ (mọi cuộc trò chuyện) | Admin cấp cho nhân viên phụ trách hỗ trợ |
| `tin_nhan.tra_loi` | Trả lời, nhận xử lý, chuyển người xử lý, đóng/mở | Admin cấp cho nhân viên phụ trách hỗ trợ |

ADMIN không cần cấp: `hasRole('ADMIN')` luôn được xem và trả lời.

**Cách cấp quyền cho nhân viên (áp dụng cho mọi quyền, không riêng chat):** khi admin bật quyền mới cho vai trò EMPLOYEE trên trang Phân quyền, hệ thống hỏi:
- **Áp dụng cho tất cả nhân viên** — mọi nhân viên thuộc vai trò có ngay quyền đó (kể cả người đã có cấu hình quyền riêng).
- **Chỉ bật ở vai trò** — chưa nhân viên nào có; admin cấp riêng từng người trong tab Người dùng. Vai trò vẫn là "trần": quyền riêng của nhân viên phải nằm trong quyền của vai trò.

API: `PUT /management/access-control/roles/{role}/permissions` nhận thêm `applyToUsers` (mặc định `true`, client cũ không đổi hành vi). `tin_nhan.su_dung` chỉ dành cho sinh viên, không hiện ở vai trò nhân viên. Nhân viên **không** có quyền thì không thấy menu, không nhận realtime, gọi API bị `403`.

Quy tắc kiểm tra ở **service** (không chỉ ở controller):

- Sinh viên: chỉ truy cập conversation có `studentId` = người đăng nhập.
- Nhân viên có `tin_nhan.xem`: thấy tất cả conversation (kể cả SV chưa có phòng); `buildingId` chỉ là bộ lọc.
- Gửi tin / gán / đóng: cần `tin_nhan.tra_loi` hoặc ADMIN.
- Nhân viên bị khóa hoặc bị thu hồi quyền: không nhận tin realtime nữa; conversation đang được gán cho người đó hiện lại ở tab "Chưa nhận".
- Sai quyền → `403`; không tồn tại → `404` (không lộ conversation của người khác).

## 5. API (tất cả `POST`)

### 5.1. Sinh viên — `/student/chat`

| Endpoint | Request | Response | Ghi chú |
|---|---|---|---|
| `POST /student/chat/conversation` | — | `ChatConversationResponse` | Lấy (hoặc tạo nếu chưa có) cuộc trò chuyện của tôi. |
| `POST /student/chat/messages/search` | `{ before?: Instant, size: 30 }` | `ChatMessagePageResponse { items, hasMore }` | Cursor theo `createdAt`, mới nhất trước. |
| `POST /student/chat/messages/send` | `{ clientMessageId, content?, attachments? }` | `ChatMessageResponse` | Conversation đang CLOSED → tự mở lại (OPEN). |
| `POST /student/chat/read` | — | `{ unreadCount: 0 }` | Reset `unreadByStudent`. |
| `POST /student/chat/unread-count` | — | `{ unreadCount }` | Badge. |
| `POST /student/chat/info` | — | `{ greeting, emergencyHotline, emergencyNote, isWorkingHours, nextOpenAt }` | Đầu khung chat. |
| `POST /student/chat/rate` | `{ rating: 1–5, comment? }` | `ChatConversationResponse` | Chỉ khi CLOSED, đánh giá 1 lần/phiên. |

### 5.2. Nhân viên — `/management/chat`

| Endpoint | Request | Response | Quyền |
|---|---|---|---|
| `POST /management/chat/conversations/search` | `{ keyword?, buildingId?, noRoomOnly?, myBuildingsOnly?, status?, scope: ALL\|MINE\|UNASSIGNED, unreadOnly?, page, size }` | `PageResponse<ChatConversationResponse>` | `tin_nhan.xem` |
| `POST /management/chat/conversations/detail` | `{ id }` | `ChatConversationDetailResponse` (kèm thông tin SV: mã, phòng, SĐT) | `tin_nhan.xem` |
| `POST /management/chat/messages/search` | `{ conversationId, before?, size }` | `ChatMessagePageResponse` | `tin_nhan.xem` |
| `POST /management/chat/messages/send` | `{ conversationId, clientMessageId, content?, attachments? }` | `ChatMessageResponse` | `tin_nhan.tra_loi` — nếu chưa ai nhận thì tự gán người gửi. |
| `POST /management/chat/conversations/assign` | `{ id, employeeId? }` (trống = nhận cho mình) | `ChatConversationResponse` | `tin_nhan.tra_loi` |
| `POST /management/chat/conversations/close` | `{ id }` | `ChatConversationResponse` | `tin_nhan.tra_loi` |
| `POST /management/chat/conversations/reopen` | `{ id }` | `ChatConversationResponse` | `tin_nhan.tra_loi` |
| `POST /management/chat/conversations/read` | `{ id }` | `{ unreadCount: 0 }` | `tin_nhan.xem` |
| `POST /management/chat/conversations/transfer` | `{ id, employeeId, note? }` | `ChatConversationResponse` | `tin_nhan.tra_loi` — nhân viên nhận phải có `tin_nhan.tra_loi` |
| `POST /management/chat/notes/send` | `{ conversationId, clientMessageId, content }` | `ChatMessageResponse` (type NOTE) | `tin_nhan.tra_loi` |
| `POST /management/chat/conversations/create-maintenance-request` | `{ id, title, description, attachmentMessageIds[] }` | `{ requestId }` | `tin_nhan.tra_loi` + `bao_tri.xu_ly` — gọi lại `SupportMaintenanceRequestService` hiện có |
| `POST /management/chat/student-context` | `{ conversationId }` | phòng, đơn đăng ký, công nợ, yêu cầu đang mở | `tin_nhan.xem` (chỉ trả phần mà người gọi có quyền xem) |
| `POST /management/chat/quick-replies/search` | `{ keyword? }` | danh sách mẫu | `tin_nhan.xem` |
| `POST /management/chat/quick-replies/save` · `/delete` | mẫu | — | ADMIN |
| `POST /management/chat/settings/detail` · `/save` | `chat_settings` | — | xem: `tin_nhan.xem`; sửa: ADMIN |
| `POST /management/chat/stats` | `{ from, to }` | số cuộc, phản hồi đầu TB, giải quyết TB, điểm TB | ADMIN / `bao_cao.xem` |
| `POST /management/chat/unread-count` | — | `{ unreadCount }` (tổng số conversation có tin chưa đọc) | `tin_nhan.xem` |

> Ở mọi endpoint quản lý, `@PreAuthorize` dạng `hasRole('ADMIN') or hasAuthority('tin_nhan.xem')` (hoặc `tin_nhan.tra_loi` cho thao tác ghi).

Validation: `content` trim, 1–2000 ký tự nếu không có tệp; tối đa 5 tệp, ảnh ≤ 5 MB, tệp ≤ 10 MB, chỉ MIME cho phép; `clientMessageId` là UUID. Rate limit gửi: ví dụ 20 tin/phút/người (tái dùng `RedisReadRateLimiter` hoặc thêm `@WriteRateLimit` tương tự).

## 6. Realtime (WebSocket)

- Thêm `"/user/queue/chat"` vào danh sách cho phép trong `WebSocketConfig.authorizeSubscription` (mọi tài khoản đăng nhập; dữ liệu đẩy tới đã được lọc theo người nhận).
- Payload thống nhất:

```json
{
  "event": "MESSAGE_CREATED | CONVERSATION_UPDATED | CONVERSATION_READ",
  "conversationId": "…",
  "message": { /* ChatMessageResponse, chỉ với MESSAGE_CREATED */ },
  "conversation": { /* ChatConversationResponse tóm tắt */ }
}
```

- **Người nhận** khi có tin mới:
  - Sinh viên gửi → mọi ADMIN + mọi nhân viên ACTIVE có `tin_nhan.xem` + chính sinh viên (đồng bộ nhiều thiết bị).
  - Nhân viên/ADMIN trả lời → sinh viên + các nhân viên/ADMIN khác có quyền (để inbox cập nhật, tránh hai người cùng trả lời).
  - Danh sách người nhận lấy từ `ChatParticipantResolver` (truy vấn user theo role ADMIN + quyền `tin_nhan.xem`), cache ngắn hạn trong Redis và xóa cache khi đổi phân quyền.
- Lớp mới `ChatRealtimePublisher` (giống `IotRealtimePublisher`) dùng `convertAndSendToUser`.
- Tin NOTE chỉ đẩy cho phía quản lý; payload gửi SV luôn đi qua bộ lọc loại bỏ NOTE.
- **Thông báo khi offline:** theo dõi phiên STOMP (`SessionConnectedEvent` / `SessionDisconnectEvent`) để biết SV có đang online. NV trả lời mà SV offline → tạo 1 `Notify` (kind chat, `targetPath` mở màn chat), **gộp**: nếu đã có Notify chat chưa đọc thì cập nhật thay vì tạo mới, tránh spam.
- Đẩy **sau khi lưu thành công**. Nếu ghi Mongo nằm trong luồng có giao dịch JPA, đăng ký `TransactionSynchronization.afterCommit` như các luồng hiện có.
- Client mất kết nối → khi nối lại thì gọi lại API `messages/search` + `unread-count` (API là nguồn chuẩn, đúng `PROJECT_RULES.md` mục 4).

## 7. Cấu trúc mã nguồn BE

```text
models/chat/ChatConversation.java          @Document("chat_conversations")
models/chat/ChatMessage.java               @Document("chat_messages")
models/chat/ChatAttachment.java
enums/ChatConversationStatus.java, ChatSenderRole.java, ChatMessageType.java
repository/ChatConversationRepository.java (MongoRepository)
repository/ChatMessageRepository.java
dto/chat/*Request.java, *Response.java     (không trả document trực tiếp)
service/chat/ChatConversationService.java  tạo/lấy, tìm kiếm, gán, đóng/mở, đọc
service/chat/ChatMessageService.java       gửi, tải lịch sử, idempotency
service/chat/ChatAccessPolicy.java         kiểm tra quyền SV / nhân viên có quyền / ADMIN
service/chat/ChatParticipantResolver.java  danh sách ADMIN + nhân viên có tin_nhan.xem; tòa của SV (có thể null)
service/chat/ChatRealtimePublisher.java    đẩy STOMP, lọc NOTE cho SV
service/chat/ChatPresenceTracker.java      SV/NV đang online (theo phiên STOMP)
service/chat/ChatWorkingHoursPolicy.java   trong/ngoài giờ, giờ mở ca kế tiếp
service/chat/ChatAutoCloseJob.java         @Scheduled tự đóng cuộc im lặng quá hạn
service/chat/ChatQuickReplyService.java, ChatSettingsService.java, ChatStatsService.java
controller/StudentChatController.java      /student/chat/**
controller/ManagementChatController.java   /management/chat/**
```

Điểm kỹ thuật:

- Cập nhật `unreadByStaff/unreadByStudent`, `lastMessage*` bằng `MongoTemplate.updateFirst` với `$inc` / `$set` (nguyên tử, không đọc-sửa-ghi).
- Tạo conversation dùng upsert theo `studentId` (index unique) để hai request đồng thời không tạo 2 cuộc.
- Gửi trùng `clientMessageId` → bắt `DuplicateKeyException`, trả lại tin đã lưu (idempotent).
- Ghi `AuditLog` cho gán / đóng / mở lại (không ghi audit từng tin nhắn).
- Mọi class theo hướng đối tượng, đặt tên đúng nghiệp vụ.

## 8. Web quản lý (`smart-dormitory-management-system`)

Feature mới `src/features/support-chat/`:

```text
api/support-chat.api.ts         gọi /management/chat/**
api/support-chat.socket.ts      subscribe /user/queue/chat qua common/services/stomp-connection.ts
types/support-chat.types.ts
pages/SupportChatPage.tsx       route /management/support-chat
components/ConversationList.tsx      tab Tất cả / Của tôi / Chưa nhận / Đã đóng; lọc tòa, "Tòa tôi phụ trách", "Chưa có phòng"; tìm kiếm; badge chưa đọc; hiện tên người đang xử lý
components/ChatThread.tsx            danh sách tin (cuộn ngược, tải thêm khi cuộn lên), nhóm theo ngày
components/ChatComposer.tsx          ô nhập, Enter gửi / Shift+Enter xuống dòng, đính kèm (tái dùng features/attachments)
components/StudentInfoPanel.tsx      mã SV, phòng/tòa hoặc "Chưa có phòng", đơn đăng ký, công nợ, yêu cầu bảo trì đang mở
components/AssigneeBar.tsx           nhận xử lý / chuyển người / đóng; cảnh báo khi người khác đang xử lý
components/QuickReplyPicker.tsx      gõ "/" chọn mẫu
components/CreateMaintenanceDialog.tsx  tạo yêu cầu bảo trì từ chat
pages/SupportChatSettingsPage.tsx    (ADMIN) giờ làm việc, hotline, tin tự động, mẫu trả lời nhanh
hooks/useSupportChat.ts
```

- Menu "Tin nhắn hỗ trợ" + badge tổng chưa đọc trên sidebar, hiện cho ADMIN và nhân viên có `tin_nhan.xem`. Ô nhập chỉ hiện khi có `tin_nhan.tra_loi` hoặc là ADMIN.
- Trang phân quyền hiện có thêm nhóm "Tin nhắn hỗ trợ" để admin cấp quyền cho nhân viên.
- Gửi kiểu optimistic: hiện tin với trạng thái "đang gửi", thay bằng tin thật khi API trả về; lỗi → `notify()` toast + nút gửi lại (giữ `clientMessageId`).
- i18n vi/en theo `app/i18n`.

**Nhân viên / ADMIN dùng màn hình riêng** (`/management/support-chat`, toàn trang trong layout quản lý). Layout quản lý **không** có nút nổi.

**Cổng sinh viên trên web:** không làm trang riêng — dùng **nút nổi góc dưới bên phải** theo mục 8A.

## 8A. Giao diện sinh viên: nút nổi "Hỗ trợ" (Web + Mobile)

Gộp 2 kênh vào **một nút nổi**: **Trợ lý AI** (tính năng `chat-ai` đã có) và **Nhắn ban quản lý** (chat mới với nhân viên).

### 8A.1. Icon

| Thành phần | Web (`lucide-react`) | Mobile (`Ionicons`) | Màu |
|---|---|---|---|
| Nút chính (đóng) | `MessagesSquare` | `chatbubbles` | nền primary, icon trắng |
| Nút chính (đang mở) | `X` | `close` | như trên |
| Trợ lý AI | `Sparkles` | `sparkles` | nền gradient tím→primary (nhận diện "AI") |
| Nhắn ban quản lý | `Headset` | `headset` | nền xanh lá/teal (nhận diện "người thật hỗ trợ") |

- Mỗi lựa chọn là **nút tròn 44px + nhãn dạng pill** bên trái: "Trợ lý AI" / "Nhắn ban quản lý". Dưới nhãn chat có dòng nhỏ trạng thái: "Đang trong giờ làm việc" (chấm xanh) hoặc "Ngoài giờ · phản hồi từ 07:30" (chấm xám) — lấy từ `/student/chat/info`.
- **Badge số tin chưa đọc** (đỏ) hiện ở **nút chính** và ở **nút Nhắn ban quản lý**; cập nhật realtime qua `/user/queue/chat`.

### 8A.2. Web — hover mở ra 2 lựa chọn

Vị trí: `position: fixed; right: 24px; bottom: 24px;` (mobile web: 16px), `z-index` trên nội dung, dưới dialog. Thay thế nút `student-portal-assistant` hiện có trong `src/common/layouts/StudentLayout.tsx`.

Hành vi:
- **Hover** vào nút chính (thiết bị có chuột, `@media (hover: hover)`) → 2 lựa chọn **bung lên phía trên** theo cột dọc. Rời chuột → thu lại sau **250 ms** (tránh nháy khi di chuột từ nút chính lên lựa chọn; vùng hover bao cả cột).
- **Click** nút chính cũng mở/đóng (cho màn cảm ứng và bàn phím). `Esc` đóng. `Tab` đi qua các lựa chọn; `aria-expanded`, `aria-label`, `role="menu"/"menuitem"`.
- Chọn **Trợ lý AI** → mở `StudentChatPopup` đã có. Chọn **Nhắn ban quản lý** → mở popup mới `StudentSupportChatPopup` (cùng kích thước, cùng vị trí, ~380×560px, trên màn nhỏ thì toàn màn hình). Khi popup đang mở, nút chính thành `X` để đóng popup.
- Ẩn trên các trang toàn khung (`viewportPage`) như hiện tại.

Hiệu ứng (CSS transition, không thêm thư viện):
- Nút chính: icon `MessagesSquare` **xoay 90° + mờ dần** sang `X` (200 ms); nền sáng hơn nhẹ; bóng đổ đậm hơn khi hover.
- 2 lựa chọn: từ `opacity: 0; transform: translateY(12px) scale(0.85)` → `opacity: 1; translateY(0) scale(1)`, `cubic-bezier(0.34, 1.56, 0.64, 1)` (nảy nhẹ), **so le**: lựa chọn gần nút chính 0 ms, lựa chọn trên 50 ms. Thu lại theo thứ tự ngược.
- Nhãn pill: trượt từ phải sang (`translateX(8px)` → `0`) + fade, trễ thêm 60 ms so với nút tròn.
- Hover từng lựa chọn: phóng `scale(1.06)`, nhãn đậm hơn.
- Nút chính có **vòng sóng (pulse)** nhẹ khi có tin chưa đọc mới; dừng sau 3 lần.
- Popup mở: `scale(0.95) + opacity 0` → `1`, `transform-origin: bottom right`, 180 ms.
- `@media (prefers-reduced-motion: reduce)`: tắt nảy/xoay/pulse, chỉ fade.
- Hỗ trợ dark mode bằng biến màu hiện có của dự án.

File web:

```text
src/features/support-chat/components/StudentSupportLauncher.tsx   nút nổi + menu 2 lựa chọn
src/features/support-chat/components/StudentSupportChatPopup.tsx  khung chat với ban quản lý (dùng lại ChatThread/ChatComposer)
src/features/support-chat/student-support-launcher.css
```

### 8A.3. Mobile — chạm mở ra 2 lựa chọn

Dùng **nút giữa của thanh tab nổi** hiện có (`src/features/home/FloatingTabBar.tsx`, đang là `sparkles` → `/assistant`). Đổi icon thành `chatbubbles`; **chạm** → mở menu thay vì vào thẳng trợ lý.

Hành vi:
- Chạm nút → lớp phủ mờ (`expo-blur`, intensity ~30, cộng nền tối 30%) phủ màn hình; 2 lựa chọn **bung lên phía trên nút** theo hình quạt/cột, kèm nhãn.
- Chạm **Trợ lý AI** → `router.push('/assistant')`. Chạm **Nhắn ban quản lý** → `router.push('/chat')`. Chạm ra ngoài, nút `close` hoặc nút Back Android → đóng.
- Badge chưa đọc trên nút giữa và trên lựa chọn chat.

Hiệu ứng (`Animated` của React Native, `useNativeDriver: true`, không thêm thư viện):
- Nút giữa xoay 135° và đổi `chatbubbles` → `close` (spring, `friction: 6`).
- Lớp phủ fade 0 → 1 trong 180 ms.
- Mỗi lựa chọn: `translateY 24 → 0`, `scale 0.6 → 1`, `opacity 0 → 1` bằng `Animated.spring`, **so le 60 ms** (`Animated.stagger`). Đóng: chạy ngược, nhanh hơn (120 ms).
- Nhấn lựa chọn: `pressScale 0.92` như các nút khác trong app (`Touchable`).
- Tôn trọng `AccessibilityInfo.isReduceMotionEnabled()` → chỉ fade.

File mobile:

```text
src/features/support/SupportLauncherMenu.tsx   lớp phủ + 2 lựa chọn + animation
src/features/home/FloatingTabBar.tsx           nút giữa mở SupportLauncherMenu
src/features/chat/ChatScreen.tsx, src/app/(app)/chat.tsx
```

## 9. Mobile sinh viên (`smart-dormitory-management-system-mobile`)

```text
src/models/chat.model.ts            ChatConversation, ChatMessage, ChatAttachment, ChatRealtimeEvent
src/enums/chat.enum.ts              ChatSenderRole, ChatMessageType, ChatConversationStatus, ChatRealtimeEvent
src/services/chat.service.ts        gọi /student/chat/**
src/features/chat/                  màn hình ChatScreen, MessageBubble, Composer, hook useChat
src/app/(app)/chat.tsx              route
```

- Nhận realtime qua `src/shared/realtime.ts` (thêm subscribe `/user/queue/chat`).
- Lối vào: **nút giữa thanh tab** mở menu 2 lựa chọn (Trợ lý AI / Nhắn ban quản lý) theo mục 8A.3; badge chưa đọc trên nút.
- Gửi ảnh: chụp/chọn ảnh → upload Cloudinary qua API attachment hiện có → gửi kèm URL.
- App trở lại foreground → tải lại tin mới + `read`.
- Đầu màn: lời chào, giờ làm việc, dòng chữ số hotline khẩn cấp (chỉ hiển thị, không có nút gọi trong app); ngoài giờ hiện dải "Ngoài giờ làm việc — phản hồi từ [giờ]".
- Hiện "Đang được hỗ trợ bởi …", trạng thái Đã gửi/Đã xem; sau khi đóng hiện thẻ đánh giá sao.
- Ảnh: nén trước khi upload (`expo-image-picker` có sẵn, quality ~0.7), xem trước trước khi gửi.

## 10. Thứ tự thực hiện

> **Làm toàn bộ trong một lần, không dừng giữa các bước.** Bảng dưới chỉ là thứ tự phụ thuộc (BE trước, rồi Web, rồi Mobile) và cách tự kiểm tra sau mỗi bước — không phải các đợt bàn giao riêng. Chỉ bỏ qua dòng *Mở rộng*.

| Bước | Nội dung | Kết quả kiểm tra |
|---|---|---|
| **P1 – BE nền** | Enum, document, repository, index; `ChatAccessPolicy`, `ChatParticipantResolver`; quyền mới; `chat_settings` mặc định | Compile `.\mvnw.cmd -DskipTests compile`; index tạo đúng trên Mongo test |
| **P2 – BE lõi** | Gửi/tải lịch sử/đọc, nhận xử lý/chuyển/đóng/mở, ghi chú nội bộ, idempotency, rate limit | Test service + Postman `postman/chat` |
| **P3 – BE realtime + vận hành** | `ChatRealtimePublisher`, kênh `/user/queue/chat`, presence + Notify khi offline, giờ làm việc + tin ngoài giờ, tự đóng 48h | 2 client STOMP; SV không bao giờ nhận NOTE; tin ngoài giờ chỉ 1 lần |
| **P4 – Web quản lý** | Inbox (chờ lâu nhất lên đầu, cảnh báo quá ngưỡng), khung chat, bảng thông tin SV, mẫu trả lời nhanh, trang cài đặt ADMIN | Build + lint + test FE; thử thật trên trình duyệt |
| **P5 – Mobile** | Màn chat, hotline/giờ làm việc, Đã gửi/Đã xem, ảnh, đánh giá | Chạy Expo, gửi/nhận 2 chiều với web |
| **P6 – Liên kết nghiệp vụ** | Tạo yêu cầu bảo trì từ chat, `student-context`, thống kê phản hồi | Yêu cầu bảo trì tạo đúng phòng/ảnh; số liệu khớp dữ liệu mẫu |
| **P7 – Hoàn thiện** | Tài liệu `FE_SUPPORT_CHAT_INTEGRATION.md`, i18n, dữ liệu demo, cập nhật kế hoạch | Demo kịch bản đầy đủ (mục 13) |
| *Mở rộng* | Push điện thoại khi offline (Expo push, cần lưu push token), tìm kiếm trong lịch sử, lưu trữ cuộc cũ | — |

Nếu được yêu cầu commit: tách commit theo từng phần (BE model, BE API, BE realtime, web, mobile), không thêm dòng Co-Authored-By/Claude.

## 10A. Hướng dẫn cho agent thực hiện

**Nhiệm vụ:** triển khai đầy đủ mục 2A, 3–9 (kể cả 8A) và 13 của tài liệu này ở cả 3 repo, trong một lần chạy. Hoàn thành khi mọi mục trong "Định nghĩa hoàn thành" bên dưới đều đạt.

**Đọc trước khi code**
- `smart-dormitory-management-system-server/PROJECT_RULES.md` và `smart-dormitory-management-system/PROJECT_RULES.md`, `smart-dormitory-management-system-mobile/AGENTS.md`.
- Mẫu Mongo + realtime: `models/notification/Notify.java`, `service/NotifyService.java`, `service/IotRealtimePublisher.java`, `config/WebSocketConfig.java`.
- Quyền: `security/PermissionCodes.java`, `security/PermissionCatalog.java` (`STUDENT_ASSIGNABLE_CODES`, `DEFAULT_EMPLOYEE_CODES`, cấu hình `RBAC_STUDENT_V1`), `security/SecurityConfig.java`.
- Nghiệp vụ liên kết: `service/SupportMaintenanceRequestService.java`, `controller/AttachmentController.java`, `repository/ResidencyRecordRepository.java`, `service/RoomResidentDirectory.java`.
- Web: `src/app/router/routes.tsx`, `navigation.config.ts`, `student-navigation.config.ts`, `src/common/constants/permissions.ts`, `src/common/services/stomp-connection.ts`, `src/features/notifications/` (làm mẫu cấu trúc feature), `src/common/layouts/StudentLayout.tsx` + `src/features/chat-ai/components/StudentChatPopup.tsx` (nút trợ lý nổi hiện có — thay bằng launcher 2 lựa chọn).
- Mobile: `src/features/home/FloatingTabBar.tsx` (nút giữa), `src/features/assistant/`, `src/shared/realtime.ts`, `src/services/notification.service.ts`, `src/models/notification.model.ts`, `src/enums/notification.enum.ts`, `src/app/(app)/notifications/`.

**Quy ước bắt buộc**
- BE: mọi API mới là `POST` (danh sách `/search`, chi tiết `/detail {id}`); không `GET/PUT/PATCH/DELETE`. Viết theo hướng đối tượng (class/service rõ trách nhiệm), không trả document trực tiếp — dùng DTO. Backend chỉ trả dữ liệu, không sinh HTML.
- Quyền: `tin_nhan.su_dung` thêm vào `STUDENT_ASSIGNABLE_CODES` **và** quyền mặc định của sinh viên (kiểm tra cấu hình RBAC sinh viên đã lưu trong DB cũng có mã mới, nếu không SV hiện tại sẽ bị `403`). `tin_nhan.xem`, `tin_nhan.tra_loi` **không** đưa vào `DEFAULT_EMPLOYEE_CODES` — admin tự cấp. ADMIN luôn qua bằng `hasRole('ADMIN')`.
- Thêm giá trị `CHAT` vào `NotifyKind` (hoặc dùng `sourceType` riêng) cho thông báo tin nhắn khi offline.
- Web: lỗi API hiện bằng toast `notify()`, không hiện banner/chữ lỗi inline. i18n vi/en.
- Mobile: interface trong `src/models`, gọi API trong `src/services`, enum trong `src/enums`.
- Chỉ nhắn tin (văn bản/ảnh/tệp). Không gọi thoại/video, không nút gọi điện, không "đang nhập…".
- Không chạy `@SpringBootTest` với `.env` trỏ DB thật; không sửa/commit `.env`.

**Định nghĩa hoàn thành**
1. BE: `.\mvnw.cmd -DskipTests compile` thành công; test service cho các ca ở mục 11 đều qua (Mongo test/embedded hoặc mock repository).
2. Web: `npm run build`, `npm run lint`, `npm test` đều qua; trang Tin nhắn hỗ trợ + trang cài đặt hiển thị và gửi/nhận realtime được khi chạy thử.
3. Mobile: `npm run typecheck` và `npm run lint` qua; màn chat gửi/nhận được với web.
4. Chạy được kịch bản demo mục 13 từ đầu đến cuối.
5. Có tài liệu tích hợp `FE_SUPPORT_CHAT_INTEGRATION.md` (đường dẫn, request/response, mã lỗi, quyền, kênh WebSocket) và Postman `postman/chat`.
6. Cập nhật tài liệu này nếu có điểm làm khác thiết kế, kèm lý do.

## 11. Kiểm thử

- **Quyền:** SV A không đọc/gửi vào conversation của SV B; nhân viên không có `tin_nhan.xem` không thấy menu, API trả `403`, không nhận realtime; nhân viên chỉ có `tin_nhan.xem` không gửi được; ADMIN không cần cấp vẫn xem và trả lời được; SV gọi `/management/chat/**` bị chặn; thu hồi quyền thì ngừng nhận tin.
- **Validation:** tin rỗng, quá 2000 ký tự, quá 5 tệp, MIME không cho phép, `clientMessageId` sai định dạng.
- **Đồng thời / lặp:** 2 request tạo conversation cùng lúc → 1 bản ghi; gửi lại cùng `clientMessageId` → không nhân đôi; nhiều tin cùng lúc → `unread` đếm đúng.
- **Trạng thái:** SV nhắn khi CLOSED → mở lại; nhân viên trả lời khi chưa ai nhận → tự gán; đánh dấu đã đọc reset đúng phía.
- **Realtime:** nối lại socket thì dữ liệu khớp API; tin không đẩy tới người không liên quan.
- **Dữ liệu biên:** SV chưa có phòng nhắn được và nhân viên có quyền thấy; SV đổi phòng sang tòa khác (cập nhật `buildingId` khi SV gửi tin tiếp theo / khi chuyển phòng hoàn tất); nhân viên bị khóa tài khoản.

## 12. Rủi ro và lưu ý

- **SimpleBroker trong bộ nhớ** chỉ chạy đúng khi BE có 1 instance. Nếu scale nhiều instance, chuyển sang Redis pub/sub hoặc broker relay (RabbitMQ) — ghi chú cho pha sau.
- Sinh viên chuyển phòng sang tòa khác: conversation cập nhật `buildingId` mới; lịch sử giữ nguyên.
- Không lưu dữ liệu nhạy cảm thừa trong snapshot (chỉ mã, tên, phòng); không log nội dung tin nhắn ra observability.
- Dung lượng: tin nhắn tăng dần — có thể đặt chính sách lưu trữ (ví dụ archive conversation đóng quá 12 tháng) ở pha sau.
- Ghi chú nội bộ lộ sang SV là lỗi nghiêm trọng → lọc ở **repository/service phía SV** (query luôn có `type != NOTE`), không chỉ ở FE; có test riêng.

## 13. Kịch bản demo (bảo vệ khóa luận)

0. SV di chuột vào nút nổi góc dưới phải (web) / chạm nút giữa (mobile) → bung 2 lựa chọn Trợ lý AI và Nhắn ban quản lý.
1. **SV chưa có phòng**, 20:00 tối: chọn Nhắn ban quản lý, hỏi "Khi nào có kết quả xét duyệt?" → nhận ngay tin ngoài giờ "phản hồi từ 07:30 sáng mai".
2. 07:40, nhân viên A mở inbox: cuộc trên cùng, nhãn "Chưa có phòng", "chờ 11 giờ" → **Nhận xử lý** → SV thấy "Nhân viên A đang hỗ trợ bạn" → A dùng mẫu `/xetduyet` trả lời.
3. SV đang ở phòng B203 gửi ảnh "vòi nước rò" → nhân viên B nhận, ghi chú nội bộ "đã báo tổ kỹ thuật", bấm **Tạo yêu cầu bảo trì** → SV nhận tin SYSTEM kèm mã yêu cầu.
4. Nhân viên A hết ca → **chuyển** một cuộc cho nhân viên C kèm ghi chú.
5. SV tắt app, nhân viên trả lời → SV thấy thông báo trong app, mở ra đúng màn chat.
6. Nhân viên đóng cuộc → SV đánh giá 5 sao → ADMIN xem **thống kê**: phản hồi đầu trung bình, điểm đánh giá.
7. Nhân viên D không được cấp quyền → không thấy menu, gọi API bị `403`.
