# KẾ HOẠCH HOÀN THIỆN LUỒNG THÔNG BÁO — Smart Dormitory Management System

*Phạm vi: `smart-dormitory-management-system-server` (Spring Boot + MongoDB + PostgreSQL) và `smart-dormitory-management-system` (React/TS). Toàn bộ dưới đây dựa trên đọc code thực tế (có file:line), không suy đoán — mục nào không xác minh được bằng code tĩnh được ghi rõ "Chưa thể xác minh". Đây chỉ là PLAN — chưa sửa code, chưa tạo file code, chưa chạy migration.*

---

## A. TÓM TẮT KIẾN TRÚC HIỆN TẠI

**Mô hình dữ liệu:** PostgreSQL giữ tài khoản/vị trí lưu trú/nghiệp vụ; MongoDB giữ 2 collection `notifies` (mục chuông cá nhân) và `announcements` (văn bản chính thức, có snapshot người nhận `resolvedRecipientIds`). WebSocket/STOMP chỉ để push realtime; REST là nguồn sự thật cho tải ban đầu/offline/reconnect và cho read/ack.

**Sơ đồ luồng hiện có (đường DUY NHẤT có notify thật, qua IoT):**

```
[Sensor/AI ngoài] --POST ingest--> IotIncidentService.ingestIncident() [@Transactional]
                                          │
                                          ├─> messagingTemplate.convertAndSend("/topic/iot/incidents", ...)  ← dashboard broadcast, KHÔNG cần auth subscribe (LỖ HỔNG)
                                          │
                                          └─> dispatchAlertNotifications()
                                                 ├─ nếu dataSource=="SIMULATED" (gần như LUÔN ĐÚNG do bug hardcode) → CHẶN, không notify SV
                                                 ├─ ResidencyRecordRepository.findActiveStudentIdsByRoomCode(roomCode) → SV đang ở phòng
                                                 ├─ findByRoleInAndActiveTrue([ADMIN,EMPLOYEE]) → ALL_STAFF
                                                 └─> NotifyService.createSystemNotify(eventId, ...)
                                                        ├─ buildNotify(): _id = UUID(sourceType:sourceId:recipientId)  ← idempotent THẬT ở DB (unique compound index)
                                                        ├─ Mongo bulkOps upsert theo batch 500 (TRƯỚC, không rollback được nếu lỗi giữa batch)
                                                        └─ convertAndSendToUser(username, "/queue/notifies", ...) theo vòng lặp (SAU, không try/catch — 1 lỗi làm hỏng cả loạt)

[Admin soạn] --> NotificationComposePage --> announcementApi.create()/notifyApi.create()
                                                 └─> AnnouncementService.publish()/claimAndDistribute() hoặc NotifyService.createDirect()
                                                        (cùng cơ chế distribute() như trên)

[FE mọi trang] --> NotificationProvider (mount ở app root, 1 lần)
                       ├─ reload(): REST getMine(100 items)+unreadCount, khi có session
                       └─ connectNotifySocket(token) → STOMP CONNECT (Authorization header, 1 LẦN, đóng băng)
                              └─ SUBSCRIBE /user/queue/notifies → upsert-by-id vào store chung
                                     └─ NotificationCenter (bell, badge) + NotifyInboxPage (đọc từ store, "phân trang" giả)
```

**4 luồng nghiệp vụ bắt buộc (đăng ký KTX, chuyển phòng, trả phòng, báo sửa chữa) + bước thanh toán (BillService) + bước nhận phòng (CheckInService) hoàn toàn KHÔNG nối vào sơ đồ trên** — xác nhận bằng grep toàn repo: chuỗi `createSystemNotify` chỉ xuất hiện ở đúng 2 file (`NotifyService.java` định nghĩa, `IotIncidentService.java` nơi gọi duy nhất).

---

## B. BẢNG KIỂM TOÁN TỪNG THÀNH PHẦN

| # | Thành phần | Hiện trạng | Bằng chứng (file:line) | Vấn đề cụ thể | Ưu tiên |
|---|---|---|---|---|---|
| B1 | `WebSocketConfig` — xác thực CONNECT | Có nhưng chưa đủ | `WebSocketConfig.java:55-86`, interceptor chỉ xử lý `StompCommand.CONNECT` | Không xử lý SUBSCRIBE/SEND/DISCONNECT | Trung bình |
| B2 | **Ủy quyền SUBSCRIBE theo destination** | **Chưa có — lỗ hổng bảo mật thật** | Grep toàn repo `AbstractSecurityWebSocketMessageBrokerConfigurer/ChannelInterceptor/SessionSubscribeEvent` → chỉ ra đúng B1 | Bất kỳ user đã CONNECT (kể cả STUDENT) có thể `SUBSCRIBE /topic/iot/incidents` và xem sự cố của MỌI phòng khác — vì `enableSimpleBroker` không ACL theo destination, chỉ `/user/**` được bảo vệ tự nhiên bởi cơ chế user-destination của Spring | **Cao** |
| B3 | `NotifyService.createSystemNotify` — idempotency | Hoàn chỉnh | `NotifyService.java:214-244` (`_id` deterministic), model `Notify.java:16-19` (`@CompoundIndex unique`), `application.properties:17` (`auto-index-creation=true`) | Idempotent THẬT ở tầng DB, không chỉ app-level | — |
| B4 | `NotifyService.distribute` — phase Mongo vs socket | Có nhưng chưa đủ | `NotifyService.java:162-189` | 2 pha tuần tự KHÔNG try/catch: lỗi 1 recipient giữa vòng lặp socket làm hỏng toàn bộ lệnh gọi (dù Mongo đã ghi đủ); retry sau đó gửi lại socket cho TẤT CẢ recipient, không chỉ phần thiếu | Trung bình |
| B5 | **Notify gọi TRƯỚC commit (anti-pattern)** | Có nhưng chưa đủ | `IotIncidentService.ingestIncident():56-222`, notify tại dòng 202, trước khi method/transaction kết thúc | Nếu lỗi sau dòng 202, rollback DB nhưng Notify đã gửi — không nên copy pattern này | Cao (làm mẫu sai nếu không sửa trước khi mở rộng) |
| B6 | Pattern AFTER_COMMIT đã có sẵn, chưa dùng cho Notify | Có nhưng chưa đủ | `AuditLogService.java:54,68-70` (`TransactionSynchronizationManager`), dùng đúng trong `BillService.pay():171-188` | Hạ tầng đúng đã tồn tại — chỉ cần tái dùng cho Notify, không cần tự chế | — |
| B7 | `AnnouncementService` publish/schedule | Có nhưng chưa đủ | `AnnouncementService.java:104-124` (publish), `184-228` (`processSchedules` thật, `@Scheduled` xác nhận chạy), `230-240` (snapshot `resolvedRecipientIds`) | (a) `publish()` thiếu catch `OptimisticLockingFailureException` → lỗi 500 xấu khi 2 admin publish cùng lúc (không gây trùng dữ liệu nhờ idempotent Notify); (b) `resolveSnapshot` lỗi → Announcement treo vĩnh viễn ở `PUBLISHING`, không dead-letter/cảnh báo | Trung bình |
| B8 | `NotificationAudienceResolver` — ALL_STUDENTS/ALL_STAFF/USERS | Hoàn chỉnh | `NotificationAudienceResolver.java:49-70,85-92` | Dedup + lọc active/deleted đúng cho mọi loại audience | — |
| B9 | `NotificationAudienceResolver` — BUILDINGS/FLOORS/ROOMS | Có nhưng chưa đủ | `NotificationAudienceResolver.java:94-137` | String-matching `Student.building/floor/roomNumber` (free-text) với `Building.name/Room.code` + regex trích số tầng từ `Floor.symbol` — có thể bỏ sót sinh viên ÂM THẦM (0 lỗi, 0 cảnh báo) nếu lệch chính tả/quy ước đánh số | Trung bình |
| B10 | **Audience BUILDINGS/FLOORS/ROOMS cho STAFF** | **Chưa có** | Grep toàn backend `assignedBuilding/managedBuilding/responsibleArea/buildingManager` → 0 kết quả | Không có khái niệm "nhân viên phụ trách khu vực" trong TOÀN BỘ model — mọi notify cho staff chỉ có thể dùng `ALL_STAFF` | Cao (chặn mục tiêu "đúng người xử lý") |
| B11 | Controllers — path & quyền | Có nhưng chưa đủ | `NotifyController.java` (`/notifications/*`), `ManagementNotifyController.java` (`/management/notifications`), `AnnouncementController.java` (`/management/announcements/*`) | `NOTIFICATION_BACKEND.md` **lỗi thời** so với code thật (doc ghi `/notifies/me/*`, thực tế `/notifications/*` — nhưng **FE đã gọi đúng path thật**, xem B16); quyền đọc inbox của SV phụ thuộc gián tiếp vào cấu hình `RolePermission` mutable (`thong_bao.xem`), không hardcode | Thấp (chỉ cần update doc) + Trung bình (rủi ro cấu hình) |
| B12 | Repositories — idempotency DB | Hoàn chỉnh | `Notify.java:16-19`, `application.properties:17` | — | — |
| B13 | Models/DTOs | Hoàn chỉnh | Đã đọc toàn bộ `models/notification/*`, `dto/notification/*` | Không mismatch field | — |
| B14 | **JWT-expiry / revoke trên session WS đang mở** | **Chưa có** | Grep toàn `config`/`security` cho `SessionDisconnectEvent/SessionConnectEvent` → 0 kết quả | Token hết hạn hoặc tài khoản bị khóa giữa phiên: REST bị chặn ngay (mỗi request re-check), nhưng session STOMP đã CONNECT vẫn tiếp tục nhận push vô thời hạn tới khi tự đóng | Trung bình (bảo mật/consistency) |
| B15 | FE `notification.socket.ts` — reconnect & token | Có nhưng chưa đủ | `notification.socket.ts:21-51` | `connectHeaders` đóng băng tại thời điểm tạo Client; auto-reconnect NỘI TẠI của stomp.js (exponential backoff) dùng lại token CŨ, không đọc token mới — nếu token hết hạn đúng lúc rớt mạng, reconnect thất bại và KHÔNG có logic bắt `onStompError` để refresh rồi reconnect lại | Cao |
| B16 | FE REST endpoints vs backend thật | **Hoàn chỉnh (đã đối chiếu lại)** | `notification.api.ts:16-92` khớp **chính xác** với `NotifyController`/`ManagementNotifyController` thật (kể cả `acknowledgement` có "ment") | Lưu ý: phát hiện ban đầu "lệch path" là so với **doc lỗi thời**, không phải so với backend thật — FE và BE THẬT khớp nhau, không có bug 404 | — |
| B17 | FE `notification.store.ts` | Chưa có (logic thật nằm ở Provider) | `notification.store.ts` (9 dòng, chỉ Context boilerplate) | Không phải bug, nhưng đặt tên sai gây hiểu nhầm — nên đổi tên hoặc gộp lại cho đúng kiến trúc | Thấp |
| B18 | FE `NotificationProvider` — lifecycle | Hoàn chỉnh | `NotificationProvider.tsx:47-93` | Connect/disconnect đúng theo session; `upsert()` đúng tinh thần ID ổn định | — |
| B19 | FE — đồng bộ multi-tab | Chưa có | Grep toàn `src` cho `BroadcastChannel/storage event` → 0 kết quả | Mỗi tab 1 kết nối STOMP độc lập, không chia sẻ state | Thấp–Trung bình |
| B20 | FE `NotifyInboxPage` — phân trang | Có nhưng chưa đủ | `NotifyInboxPage.tsx` (lọc trong 100 item tải sẵn, không gọi lại REST theo page) | Thông báo cũ hơn 100 item mới nhất KHÔNG BAO GIỜ hiển thị được | Cao |
| B21 | FE `NotificationCenter` — targetPath navigation | Có nhưng chưa đủ | `NotificationCenter.tsx` + `StudentLayout.tsx:102-114`/`DashboardLayout.tsx:106-118` | Không tự kiểm tra role trước khi `navigate(targetPath)` — chỉ được bảo vệ gián tiếp bởi router guard (bounce âm thầm, không báo lỗi) | Trung bình |
| B22 | FE `NotificationComposePage` — bug Lên lịch | **Có bug rõ ràng** | Nút "Gửi" luôn `submit(false)` → gọi `publish()` ngay bất kể `scheduleMode` | Chọn "Lên lịch" + bấm "Gửi" = publish NGAY, không chờ `scheduledAt` | Cao |
| B23 | FE `iot-incident.socket.ts` / `IotIncidentsPage` | Có bug xác thực | `IotIncidentsPage.tsx:104` đọc `localStorage.getItem('access_token')` — key này KHÔNG BAO GIỜ được set ở đâu trong app (session thật nằm ở `smart-dorm.auth`) | Token luôn rỗng → dashboard IoT CONNECT với `Authorization: Bearer ` (rỗng) | Cao |
| B24 | IoT — phân biệt REAL/SIMULATED | **Chưa có cho production đa phòng** | `IotIncidentService.java:62-75` hardcode REAL chỉ cho `deviceId=="ESP32_IOT_01" && roomCode=="A101"` | Mọi phòng/thiết bị khác bị gán SIMULATED → **SV KHÔNG BAO GIỜ nhận notify sự cố thật** ngoài 1 cặp demo | **Cao — chặn toàn bộ mục tiêu "cảnh báo bất thường" của đề bài** |
| B25 | IoT — notify đúng SV trong phòng, kể cả nhiều SV | Hoàn chỉnh (phụ thuộc B24) | `IotIncidentService.java:259-270`, `ResidencyRecordRepository.findActiveStudentIdsByRoomCode` | Xử lý đúng multi-occupant, transfer, checkout, tài khoản khóa | — |
| B26 | IoT — targetPath cho SV | **Bug cụ thể** | `IotIncidentService.java:299` set targetPath `/management/iot-incidents/{id}` cho MỌI recipient kể cả SV; route này bị `RequireRole allowed={['ADMIN','EMPLOYEE']}` (`routes.tsx:113-114`) | SV click vào notify sự cố bị redirect âm thầm về trang chủ — không có trang chi tiết sự cố nào cho SV | Cao |
| B27 | RBAC — notify khi đổi role/permission/khóa TK | Chưa có | `AccessControlService.java` không inject `NotifyService` (xác nhận qua B.1 danh sách 3 call site) | 0 notify cho `updateRolePermissions/updateUserRole/updateUserStatus/updateEmployeePermissions` | Trung bình |
| B28 | RBAC — khả năng enumerate affected users | Hoàn chỉnh (sẵn sàng) | `UserRepository.findByRole/findByRoleIn`, đã dùng trong `AccessControlService.getStudentUsers/getEmployeeUsers` | Không cần hạ tầng mới để notify đúng người bị ảnh hưởng theo role | — |
| B29 | RBAC/HTTP — quyền đọc lại mỗi request | Hoàn chỉnh | `JwtAuthenticationFilter.java:34-51`, JWT KHÔNG chứa permission (`JwtService.java:37-51`) | Quyền mới có hiệu lực ngay request kế tiếp, không cần re-login | — |
| B30 | **4 luồng nghiệp vụ bắt buộc — có notify không** | **Chưa có — xác nhận tuyệt đối** | Grep toàn repo `createSystemNotify` → chỉ 2 file (xem mục A) | `RegistrationService`, `RoomTransferRequestService`, `RoomCheckoutRequestService`, `SupportMaintenanceRequestService`, `BillService`, `CheckInService` đều 0 lời gọi notify | **Cao nhất — đây là mục tiêu chính của đề bài** |

---

## C. MA TRẬN SỰ KIỆN → NGƯỜI NHẬN → NỘI DUNG → ROUTE → IDEMPOTENCY

Quy ước chung cho TẤT CẢ dòng dưới: `eventId` đề xuất = `"<SOURCE_TYPE>:<requestId>:<transitionCode>"` (ví dụ `"ROOM_TRANSFER:RTF-123:APPROVED"`) — vì `buildNotify()` đã tự ghép thêm `recipientId` vào `_id` (`sourceType:sourceId:recipientId`), nên chỉ cần `sourceId` ổn định là đủ; **transitionCode phải nằm trong `sourceId`** (không phải chỉ requestId) vì nếu không, 2 transition khác nhau của CÙNG 1 request (ví dụ APPROVED rồi sau đó REOPENED) sẽ bị coi là cùng 1 Notify và bị upsert chặn — đây là điểm thiết kế quan trọng cần chốt ở mục G.

### C.1 — Đăng ký KTX (Registration)

| Sự kiện | File:method | Trước→Sau | Người nhận & quy tắc | targetPath đề xuất | eventId đề xuất | Điều kiện không gửi | Việc cần bổ sung |
|---|---|---|---|---|---|---|---|
| Nộp đơn | `RegistrationService.create():147` | –→PENDING_PAYMENT | SV chủ đơn (xác nhận+hạn thanh toán) | `/student/registrations/{id}` | `REGISTRATION:{id}:SUBMITTED` | — | Thêm notify sau commit |
| Duyệt (qua thanh toán) | `RegistrationService.pay()`→`finalizeApproval():295-301` | PENDING_PAYMENT→APPROVED | SV chủ đơn (ưu tiên IMPORTANT — biết ngày nhận phòng) | `/student/registrations/{id}` | `REGISTRATION:{id}:APPROVED` | — | Thêm notify sau commit; sửa `processedBy` hardcode "system" trước khi dùng làm actor hiển thị |
| Từ chối | `RegistrationService.reject():316` | PENDING_PAYMENT/PAID→REJECTED | SV chủ đơn, kèm `processedNote` | `/student/registrations/{id}` | `REGISTRATION:{id}:REJECTED` | — | Thêm notify sau commit, nội dung PHẢI kèm lý do |
| SV tự huỷ | `RegistrationService.cancel():215` | PENDING_PAYMENT/PAID→CANCELLED | SV chủ đơn (xác nhận) | `/student/registrations/{id}` | `REGISTRATION:{id}:CANCELLED` | — | Thêm notify sau commit (ưu tiên thấp) |
| Hết hạn | `RegistrationService.expireIfNeeded():364` | PENDING_PAYMENT→EXPIRED | SV chủ đơn | `/student/registrations/{id}` | `REGISTRATION:{id}:EXPIRED` | — | **Phải thêm scheduler mới** (hiện LAZY-only — nếu SV không mở app thì giường treo vĩnh viễn, không ai được báo) |
| Yêu cầu nhận phòng | `CheckInRecordFactory.createForApprovedRegistration():55` | –→CheckInStatus.PENDING | SV chủ đơn ("vui lòng hoàn tất nhận phòng") | `/student/check-in/{id}` | `CHECKIN:{id}:CREATED` | — | Gộp với notify APPROVED ở trên (cùng 1 notify, 2 targetPath không khả thi — chọn 1, đề xuất là trang check-in) |
| Hoàn tất nhận phòng | `CheckInService.submit():116` | PENDING→COMPLETED | Staff (ALL_STAFF — biết SV đã nhận phòng để đối chiếu bàn giao) | `/management/check-in/{id}` | `CHECKIN:{id}:COMPLETED` | — | Thêm notify sau commit |

### C.2 — Chuyển phòng (Room Transfer)

| Sự kiện | File:method | Trước→Sau | Người nhận & quy tắc | targetPath đề xuất | eventId đề xuất | Điều kiện không gửi | Việc cần bổ sung |
|---|---|---|---|---|---|---|---|
| Nộp đơn | `RoomTransferRequestService.create():134-157` / `createFromCheckIn():159-176` | –→PENDING | Staff (ALL_STAFF — chưa có cơ chế theo tòa, xem B10) | `/management/room-transfer-requests/{id}` | `ROOM_TRANSFER:{id}:SUBMITTED` | — | Thêm notify sau commit |
| Duyệt — hoàn tất ngay | `approve():424-427` | PENDING→APPROVED | SV chủ đơn | `/student/room-transfer-requests/{id}` | `ROOM_TRANSFER:{id}:APPROVED` | — | Thêm notify sau commit |
| Duyệt — chờ tất toán | `approve():428-434` | PENDING→AWAITING_SETTLEMENT | SV chủ đơn (kèm số tiền cần nộp/được hoàn) | `/student/room-transfer-requests/{id}` | `ROOM_TRANSFER:{id}:AWAITING_SETTLEMENT` | — | Thêm notify sau commit |
| Từ chối | `reject():479` | PENDING→REJECTED | SV chủ đơn + lý do | `/student/room-transfer-requests/{id}` | `ROOM_TRANSFER:{id}:REJECTED` | — | Thêm notify sau commit |
| Xác nhận đã hoàn trả | `markRefunded():441-466` | (không đổi status trực tiếp, trigger syncSettlement) | SV chủ đơn (nếu dẫn tới APPROVED) | `/student/room-transfer-requests/{id}` | `ROOM_TRANSFER:{id}:APPROVED` (dùng chung key với nhánh tất toán xong) | Chỉ gửi nếu `syncSettlement` thực sự đổi sang APPROVED | Thêm notify sau commit |
| Tất toán xong (thanh toán bill) | `syncSettlementAfterPayment()`→`syncSettlement():521-524` | AWAITING_SETTLEMENT→APPROVED | SV chủ đơn + Staff (biết hồ sơ sẵn sàng) | `/student/room-transfer-requests/{id}` | `ROOM_TRANSFER:{id}:APPROVED` | — | Thêm notify sau commit (dùng CÙNG eventId với nhánh `approve()` ở trên vì cùng transitionCode — xem lưu ý idempotency) |
| Hết hạn tất toán | `syncSettlement():536-537` | AWAITING_SETTLEMENT→EXPIRED | SV chủ đơn (mất lượt, giường nhả lại) | `/student/room-transfer-requests/{id}` | `ROOM_TRANSFER:{id}:EXPIRED` | — | **Rủi ro vận hành nghiêm trọng**: không có `@Scheduled` nào cho luồng này (grep xác nhận) — nếu SV không mở app, GIƯỜNG đích bị RESERVED vĩnh viễn. Cần thêm scheduler + notify |
| Force-complete | `forceComplete():500-504` | AWAITING_SETTLEMENT/EXPIRED→APPROVED | SV chủ đơn + lý do xử lý ngoại lệ | `/student/room-transfer-requests/{id}` | `ROOM_TRANSFER:{id}:APPROVED` | — | Thêm notify sau commit |

### C.3 — Trả phòng (Room Checkout)

| Sự kiện | File:method | Trước→Sau | Người nhận & quy tắc | targetPath đề xuất | eventId đề xuất | Điều kiện không gửi | Việc cần bổ sung |
|---|---|---|---|---|---|---|---|
| Nộp đơn | `RoomCheckoutRequestService.create():117-154` | –→PENDING | Staff (ALL_STAFF) | `/management/room-checkout-requests/{id}` | `ROOM_CHECKOUT:{id}:SUBMITTED` | — | Thêm notify sau commit |
| Duyệt — hết nợ ngay | `approve():326-329` | PENDING→APPROVED | SV chủ đơn | `/student/room-checkout-requests/{id}` | `ROOM_CHECKOUT:{id}:APPROVED` | — | Thêm notify sau commit |
| Duyệt — còn nợ | `approve():322-325` | PENDING→AWAITING_SETTLEMENT | SV chủ đơn (số tiền cần nộp/được hoàn) | `/student/room-checkout-requests/{id}` | `ROOM_CHECKOUT:{id}:AWAITING_SETTLEMENT` | — | Thêm notify sau commit |
| Từ chối | `reject():341` | PENDING→REJECTED | SV chủ đơn + lý do | `/student/room-checkout-requests/{id}` | `ROOM_CHECKOUT:{id}:REJECTED` | — | Thêm notify sau commit |
| Tất toán xong (lazy/thanh toán) | `syncSettlement():404` (gọi từ `syncSettlementAfterPayment` hoặc GET) | AWAITING_SETTLEMENT→APPROVED | SV chủ đơn + Staff | `/student/room-checkout-requests/{id}` | `ROOM_CHECKOUT:{id}:APPROVED` | — | Thêm ở **cả 2 nơi** (`approve()` dòng 326-328 VÀ `syncSettlement()` dòng 402-407 — logic không dùng chung method, phải sửa 2 chỗ hoặc refactor gộp trước) |
| **Chính thức rời phòng** | `vacate():429-460` — điểm hội tụ của 4 trigger (approve ngay, lazy-sync, scheduler, force-complete) | APPROVED(vacatedAt=null)→APPROVED(vacatedAt set) | SV chủ đơn (xác nhận chính thức đã rời KTX) + Staff (giường trống, sẵn sàng cho thuê lại) | `/student/room-checkout-requests/{id}` | `ROOM_CHECKOUT:{id}:VACATED` | — | **Ưu tiên cao nhất của luồng này** — thêm 1 lời gọi notify DUY NHẤT ngay trong `vacate()` (điểm hội tụ, không cần lặp code ở 4 nơi) |
| Scheduler tự động giải phóng | `RoomCheckoutScheduler.finalizeDueCheckouts():20-30`→`vacate()` | (như trên, qua đường tự động hàng giờ) | (như trên) | (như trên) | (như trên — CÙNG eventId vì cùng transitionCode VACATED, idempotent tự chặn trùng) | — | Tự động có nếu sửa `vacate()` ở trên — không cần sửa riêng scheduler |
| Force-complete | `forceComplete():363,371` | AWAITING_SETTLEMENT/khác→APPROVED+vacate | SV chủ đơn + lý do | `/student/room-checkout-requests/{id}` | `ROOM_CHECKOUT:{id}:VACATED` | — | Tự động có nếu sửa `vacate()` |

### C.4 — Báo sửa chữa/bảo trì (Support Maintenance)

| Sự kiện | File:method | Trước→Sau | Người nhận & quy tắc | targetPath đề xuất | eventId đề xuất | Điều kiện không gửi | Việc cần bổ sung |
|---|---|---|---|---|---|---|---|
| Tạo yêu cầu | `create():70-95` / `createFromCheckIn():97-113` | –→PENDING | Staff (ALL_STAFF — **không có field assignee**, xem B10) | `/management/maintenance-requests/{id}` | `MAINTENANCE:{id}:SUBMITTED` | — | Thêm notify sau commit |
| Tiếp nhận | `receive():159` | PENDING→RECEIVED | SV chủ đơn (biết đã có người xử lý) | `/student/maintenance-requests/{id}` | `MAINTENANCE:{id}:RECEIVED` | — | Thêm notify sau commit |
| Từ chối | `reject():172` | PENDING→REJECTED | SV chủ đơn + lý do | `/student/maintenance-requests/{id}` | `MAINTENANCE:{id}:REJECTED` | — | Thêm notify sau commit |
| Đã sửa | `markRepaired():185` | RECEIVED/REOPENED→REPAIRED | SV chủ đơn (xác nhận giúp + **cảnh báo nếu có Bill phát sinh** — dòng 205-208) | `/student/maintenance-requests/{id}` | `MAINTENANCE:{id}:REPAIRED` | — | Thêm notify sau commit; **PHẢI kèm cảnh báo khoản phí nếu `costResponsibility==STUDENT`** — hiện SV có thể bị tính tiền mà không biết |
| SV xác nhận ổn | `confirmByStudent()` nhánh done, dòng 258 | REPAIRED→COMPLETED | Staff đã xử lý (không target được — ALL_STAFF, ưu tiên thấp) | `/management/maintenance-requests/{id}` | `MAINTENANCE:{id}:COMPLETED` | — | Thêm notify sau commit (ưu tiên thấp) |
| SV phản hồi chưa ổn | `confirmByStudent()` nhánh else, dòng 262 | REPAIRED→REOPENED | Staff đã xử lý trước đó — **quan trọng nhất cần đúng người, nhưng hiện không có field assignee để target** | `/management/maintenance-requests/{id}` | `MAINTENANCE:{id}:REOPENED` | — | Thêm notify (tạm ALL_STAFF); về lâu dài cần thêm field `assignee` để target đúng người |
| Auto-confirm quá hạn | `autoConfirmIfDue():276` (lazy, qua GET) | REPAIRED→COMPLETED | SV + Staff (transition ẨN nhất, dễ bị bỏ sót) | `/student/maintenance-requests/{id}` | `MAINTENANCE:{id}:AUTO_COMPLETED` | — | Thêm notify; vì đây là lazy-trigger từ GET, cần test kỹ để không gửi trùng mỗi lần có người GET (idempotency Mongo đã bảo vệ, nhưng cần test) |

### C.5 — Thanh toán & nhận phòng (dùng chung bởi nhiều luồng)

| Sự kiện | File:method | Người nhận | targetPath | eventId | Việc cần bổ sung |
|---|---|---|---|---|---|
| Thanh toán hoá đơn tất toán/bảo trì | `BillService.pay():156-190` | SV (xác nhận đã thanh toán) + Staff (nếu cần) | `/student/bills/{id}` | `BILL:{id}:PAID` | Thêm notify theo pattern `recordSuccessAfterCommit` **đã có sẵn ngay trong cùng method** (dòng 171-188) — chỉ cần thêm 1 lời gọi notify cạnh lời gọi audit log hiện có |
| Cấn trừ nợ tự động khi trả phòng | `BillService.offsetDebtWithCredit():229-231` | SV (biết tiền hoàn bị trừ nợ cũ) | `/student/bills` | `BILL:{sourceId}:OFFSET` | Thêm notify sau commit |
| Hoàn tất nhận phòng (mọi nguồn) | `CheckInService.submit():116` | Staff (ALL_STAFF) | `/management/check-in/{id}` | `CHECKIN:{id}:COMPLETED` | Thêm notify sau commit |

### C.6 — Cảnh báo IoT (sau khi sửa B24/B26)

| Sự kiện | Người nhận | targetPath | eventId | Điều kiện không gửi |
|---|---|---|---|---|
| Sự cố mới/leo thang | Toàn bộ SV đang ở phòng (đã đúng, B25) | **`/student/iot-incidents/{id}` (route MỚI cần tạo cho SV — xem D)**, KHÔNG dùng `/management/iot-incidents/{id}` | `incident.getEventId()` (đã có) | `dataSource=="SIMULATED"` **sau khi sửa bug B24** mới áp dụng đúng — hiện tại điều kiện này SAI, chặn hầu hết sự cố thật |
| Sự cố mới/leo thang | ALL_STAFF (đã đúng) | `/management/iot-incidents/{id}` (giữ nguyên, đúng cho staff) | (như trên, recipient khác nhau → `_id` khác nhau nên không đụng nhau) | — |

### C.7 — Phân quyền (RBAC) — đề xuất bổ sung

| Sự kiện | File:method | Người nhận & quy tắc | targetPath | eventId | Điều kiện không gửi |
|---|---|---|---|---|---|
| Đổi quyền theo role (bulk) | `AccessControlService.updateRolePermissions():80-129` | `userRepository.findByRole(role)` — **đúng người bị ảnh hưởng, không broadcast** | `/profile` hoặc `/notifications` | `RBAC:{role}:PERMISSIONS_UPDATED:{timestamp hoặc version}` | Chỉ gửi nếu danh sách quyền thực sự thay đổi (so sánh trước/sau) |
| Đổi role 1 user | `updateUserRole():131-162` | user đó (`target`) | `/profile` | `RBAC:{userId}:ROLE_CHANGED` | — |
| Khóa/mở khóa tài khoản | `updateUserStatus():215-238` | user đó | — (nếu khóa, có thể không cần gửi vì họ không đăng nhập được nữa; nếu MỞ khóa thì cần) | `RBAC:{userId}:STATUS_CHANGED` | Không gửi khi khóa (user sẽ bị 401 ngay) |
| Cấp quyền riêng cho nhân viên | `updateEmployeePermissions():164-213` | user đó | `/profile` | `RBAC:{userId}:EMPLOYEE_PERMISSIONS_UPDATED` | — |

---

## D. KẾ HOẠCH TRIỂN KHAI THEO GIAI ĐOẠN

**Nguyên tắc xuyên suốt mọi giai đoạn:** mọi lời gọi `notifyService.createSystemNotify(...)` mới PHẢI theo pattern AFTER_COMMIT (dùng `TransactionSynchronizationManager`/`@TransactionalEventListener(phase = AFTER_COMMIT)`, giống `AuditLogService.recordSuccessAfterCommit`) — **KHÔNG** copy cách gọi trực tiếp trong `@Transactional` như `IotIncidentService` đang làm (B5).

### Giai đoạn 0 — Sửa lỗi chặn đường (bắt buộc trước khi làm bất cứ gì khác)

| # | Việc | File/module | Thay đổi | Kết quả mong đợi |
|---|---|---|---|---|
| 0.1 | Vá lỗ hổng STOMP SUBSCRIBE | `WebSocketConfig.java` (thêm xử lý `StompCommand.SUBSCRIBE` trong interceptor hiện có) | Chặn SUBSCRIBE tới `/topic/iot/incidents` nếu Principal không có `ROLE_ADMIN`/`ROLE_EMPLOYEE`; (tùy chọn) tổng quát hóa thành cơ chế ACL theo prefix destination | STUDENT không còn subscribe được topic broadcast của staff |
| 0.2 | Sửa hardcode REAL/SIMULATED | `IotIncidentService.java:62-75` | Bỏ điều kiện hardcode `ESP32_IOT_01`/`A101`; tin tưởng `dataSource` do caller (dịch vụ AI/rule-engine) gửi lên, chỉ validate thiết bị đã đăng ký | SV ở mọi phòng có thể nhận notify sự cố thật |
| 0.3 | Sửa targetPath IoT cho SV | `IotIncidentService.java:299` + FE: thêm route mới | BE: set targetPath khác nhau theo recipient (SV → route mới, staff → route cũ); FE: thêm trang chi tiết sự cố read-only cho SV tại route mới + đăng ký trong `routes.tsx` dưới `RequireRole allowed={['STUDENT']}` | SV click vào notify sự cố mở được trang xem chi tiết, không bị bounce |
| 0.4 | Sửa token sai key ở IoT dashboard FE | `IotIncidentsPage.tsx:104` | Đổi sang lấy `session.accessToken` qua `useAuthStore()` giống `NotificationProvider.tsx:81` | Dashboard IoT của staff kết nối WS với token thật |
| 0.5 | Sửa bug "Lên lịch" publish ngay | `NotificationComposePage.tsx` hàm `submit()` | Khi `scheduleMode==='scheduled'`, KHÔNG gọi `announcementApi.publish()` sau `create()` — để scheduler backend tự publish đúng giờ | Chọn lên lịch thì không bị publish ngay |

### Giai đoạn 1 — Hạ tầng dùng chung cho notify nghiệp vụ (làm trước khi đụng vào từng luồng)

| # | Việc | File/module | Thay đổi | Kết quả mong đợi |
|---|---|---|---|---|
| 1.1 | Chuẩn hóa pattern AFTER_COMMIT cho Notify | Mới: helper/wrapper (ví dụ `BusinessNotifier` hoặc method tiện ích trong `NotifyService`) dùng `TransactionSynchronizationManager`, theo mẫu `AuditLogService.recordSuccessAfterCommit` | Cung cấp 1 API duy nhất `notifyAfterCommit(eventId, title, content, kind, priority, targetPath, requiresAck, recipients)` mà mọi service nghiệp vụ gọi, tự động trì hoãn tới sau commit | Không còn risk notify-trước-commit khi mở rộng sang 4 luồng |
| 1.2 | Chốt quy ước `eventId` có transitionCode | Convention doc (không phải migration) | Áp dụng format `"{SOURCE}:{requestId}:{TRANSITION}"` nhất quán cho mọi call site mới (xem mục C) | Tránh bug "2 transition khác nhau bị coi là 1 Notify" |
| 1.3 | Thêm field `assignee`/`handledBy` cho SupportMaintenanceRequest (quyết định kiến trúc — xem mục G) | `models/SupportMaintenanceRequest.java` + migration Postgres + `receive()` set field này | Cho phép target đúng người xử lý khi REOPENED, thay vì ALL_STAFF | Giảm spam staff không liên quan |
| 1.4 | Sửa `publish()` thiếu catch OptimisticLockingFailureException | `AnnouncementService.java:104-124` | Bắt exception, trả `ApiException(CONFLICT, ...)` rõ ràng | Không còn lỗi 500 khi 2 admin publish cùng lúc |
| 1.5 | Cảnh báo/dead-letter cho Announcement treo ở PUBLISHING | `AnnouncementService.processSchedules():203-217` | Nếu `resolveSnapshot` lỗi quá N lần, chuyển status sang trạng thái lỗi riêng (cần thêm enum) hoặc ghi audit log mức CRITICAL để admin thấy | Announcement không treo vĩnh viễn âm thầm |

### Giai đoạn 2 — Thêm notify cho 4 luồng nghiệp vụ (theo đúng ma trận C.1–C.5)

Thứ tự đề xuất theo mức độ rủi ro vận hành và độ phức tạp tăng dần:

1. **2a. Báo sửa chữa/bảo trì** (đơn giản nhất, 1 state machine tuyến tính) — thêm notify tại 7 điểm C.4, ưu tiên `markRepaired()` (cảnh báo phí) và `confirmByStudent()` nhánh REOPENED trước.
2. **2b. Đăng ký KTX** — thêm notify tại 7 điểm C.1; xử lý riêng vấn đề `PAID` không persist (quyết định ở mục G); **bắt buộc thêm scheduler mới cho EXPIRE** (hiện lazy-only).
3. **2c. Trả phòng** — thêm notify tại `vacate()` (điểm hội tụ, ưu tiên cao nhất của luồng này) trước, sau đó các điểm còn lại ở C.3; sửa song song risk 2-transaction-tách-rời ở `StudentBillController.pay()` (không bắt buộc cho notify nhưng nên làm cùng lúc vì cùng vùng code).
4. **2d. Chuyển phòng** — thêm notify tại các điểm C.2; **bắt buộc thêm scheduler mới cho EXPIRE** (hiện lazy-only, rủi ro giường bị treo RESERVED vĩnh viễn — nghiêm trọng hơn Registration vì là tài nguyên vật lý).
5. **2e. BillService/CheckInService** (dùng chung) — thêm notify tại C.5, đặc biệt `BillService.pay()` vì đã có sẵn pattern AFTER_COMMIT ngay trong method.

### Giai đoạn 3 — RBAC

| # | Việc | File/module | Thay đổi |
|---|---|---|---|
| 3.1 | Notify khi đổi quyền theo role (bulk) | `AccessControlService.updateRolePermissions():80-129` | Dùng `userRepository.findByRole(role)` (đã có), chỉ notify nếu diff quyền trước/sau thực sự khác |
| 3.2 | Notify khi đổi role/status/quyền riêng 1 user | `updateUserRole/updateUserStatus/updateEmployeePermissions` | Notify `target`, bỏ qua trường hợp khóa tài khoản (user sẽ bị chặn REST ngay, không cần notify) |
| 3.3 | (Tùy chọn, nếu cần) Force-disconnect STOMP khi khóa tài khoản | `WebSocketConfig` + session registry | Thêm `SessionDisconnectEvent`/theo dõi session theo userId, chủ động đóng khi `updateUserStatus(active=false)` | Giải quyết B14 |

### Giai đoạn 4 — Frontend infra

| # | Việc | File |
|---|---|---|
| 4.1 | Sửa reconnect token-aware ở stomp.js | `notification.socket.ts` — bắt `onStompError`, nếu lỗi liên quan auth thì gọi refresh token rồi `client.deactivate()` + reconnect bằng `connectHeaders` mới (không dựa vào closure cũ) |
| 4.2 | Sửa phân trang giả | `NotifyInboxPage.tsx` — gọi `getMine(page, size)` thật theo UI pagination, hoặc thêm "load more" |
| 4.3 | (Tùy chọn) Đồng bộ multi-tab | Thêm `BroadcastChannel` cho unread count / dedupe giữa tab |
| 4.4 | Validate targetPath theo audienceType khi soạn thông báo | `NotificationComposePage.tsx` — không cho phép gõ tự do route admin-only khi audience là SV |

---

## E. KẾ HOẠCH KIỂM THỬ

**BE (unit/integration):**
- Mỗi state transition mới (C.1–C.5): test notify được tạo đúng 1 lần, đúng recipient, đúng targetPath, đúng `eventId`; test gọi lại với cùng input (retry) KHÔNG tạo Notify trùng (idempotency DB).
- Test notify chỉ gửi SAU khi transaction commit: giả lập exception sau khi set status nhưng trước return → assert KHÔNG có Notify nào được tạo (rollback đúng).
- Test `AccessControlService.updateRolePermissions`: chỉ user có role đó nhận notify, không broadcast ALL_STAFF/ALL_STUDENTS.
- Test STOMP: user không có `ROLE_ADMIN/EMPLOYEE` SUBSCRIBE `/topic/iot/incidents` → bị reject (sau Giai đoạn 0.1).
- Test `NotificationAudienceResolver` BUILDINGS/FLOORS/ROOMS với dữ liệu lệch chính tả building name → xác nhận có log cảnh báo (cần thêm log nếu chưa có) khi 0 match.

**FE:**
- Test `notification.socket.ts` reconnect sau khi token hết hạn giữa lúc rớt mạng (mock token expired + network drop) → assert có gọi refresh + reconnect lại thành công.
- Test `NotifyInboxPage` với > 100 thông báo → assert "load more"/pagination thật gọi REST đúng page.
- Test targetPath validation ở `NotificationComposePage` khi audience=ALL_STUDENTS + targetPath admin-only → bị chặn ở UI.
- Test click notify IoT từ SV → mở đúng trang chi tiết mới (route 0.3), không bounce về home.

**End-to-end:**
- Online: SV submit yêu cầu (bất kỳ 1 trong 4 luồng) → staff duyệt → SV thấy notify realtime qua socket (không cần refresh).
- Offline: SV tắt app lúc được duyệt → mở lại app → thấy notify qua REST `getMine()` (store upsert không trùng với lần socket có thể tới sau).
- Reconnect: mất mạng giữa lúc có notify mới → khi có mạng lại, socket reconnect bằng token hiện hành, không mất/trùng thông báo (dedupe theo id).
- Token hết hạn: access token hết hạn trong lúc đang mở socket → xác nhận hành vi theo Giai đoạn 4.1 (reconnect có refresh).
- Nhiều tab: mở 2 tab cùng tài khoản SV → cả 2 đều nhận notify, không có lỗi (dù không đồng bộ state giữa tab, mỗi tab tự nhận đúng).
- Nhiều SV cùng phòng: 1 sự cố IoT ở phòng có 2+ SV → cả 2 đều nhận notify (đã verify logic BE đúng ở B25, cần test E2E xác nhận cả socket thật).
- Rollback: giả lập lỗi DB giữa 1 transition (ví dụ `approve()` throw sau khi set status nhưng trước save) → xác nhận KHÔNG có notify rò ra.
- Retry: gọi lại API duyệt/ingest với cùng điều kiện (network timeout giả lập ở client, retry từ FE) → xác nhận không có notify trùng ở phía người nhận.
- Quyền truy cập: SV A thử mở `targetPath` của notify thuộc SV B (sửa tay localStorage/network tab) → router guard chặn đúng (BE vẫn là nơi thực thi quyền dữ liệu thật, không chỉ chặn route).
- Chống gửi trùng khi nhiều GET đồng thời (luồng lazy-sync như RoomTransfer/RoomCheckout/Maintenance): bắn nhiều request GET song song đúng lúc transition xảy ra → xác nhận chỉ 1 Notify được tạo (nhờ Mongo unique index).

---

## F. TIÊU CHÍ NGHIỆM THU

**Theo giai đoạn:**
- **GĐ 0:** 0% request SUBSCRIBE trái phép thành công tới `/topic/iot/incidents` từ role STUDENT; sự cố IoT ở phòng bất kỳ (không chỉ A101) tạo được notify cho SV; SV mở được trang chi tiết sự cố của phòng mình; dashboard IoT staff connect bằng token thật; chọn "Lên lịch" không bị publish ngay.
- **GĐ 1:** Có 1 API/method dùng chung cho notify-after-commit, được ít nhất 1 luồng nghiệp vụ dùng thử thành công (không còn gọi trực tiếp kiểu IotIncidentService); `eventId` convention được áp dụng nhất quán trong code mới.
- **GĐ 2 (từng luồng):** 100% transition liệt kê trong ma trận C tương ứng của luồng đó tạo đúng 1 Notify cho đúng người nhận, có targetPath mở được đúng quyền; retry không tạo trùng; scheduler mới (Registration/RoomTransfer EXPIRE) chạy đúng chu kỳ và có notify kèm theo.
- **GĐ 3:** Đổi quyền theo role chỉ notify đúng user có role đó (verify bằng test với ≥2 role khác nhau đồng thời tồn tại, chỉ 1 role nhận được).
- **GĐ 4:** Inbox hiển thị được thông báo thứ 101+ (sau khi sửa phân trang); socket tự phục hồi sau khi token hết hạn + rớt mạng, không cần người dùng F5.

**Toàn hệ thống:** Một sinh viên bất kỳ, với bất kỳ 1 trong 4 loại yêu cầu, luôn thấy đúng và đủ các cập nhật trạng thái quan trọng trong chuông thông báo của mình — kể cả khi offline lúc xảy ra sự kiện — và mọi click vào thông báo mở đúng trang nội dung tương ứng với quyền của họ, không có trường hợp nào bị bounce âm thầm.

---

## G. RỦI RO, QUYẾT ĐỊNH KIẾN TRÚC CẦN CHỐT, ĐIỂM CHƯA THỂ XÁC MINH

**Quyết định cần chốt trước khi code (ảnh hưởng thiết kế, không thể tự quyết thay):**

1. **Cơ chế "staff phụ trách khu vực"** (B10): hiện KHÔNG tồn tại trong model. Cần quyết định: (a) giữ ALL_STAFF cho mọi thông báo staff (đơn giản nhưng gây spam khi hệ thống lớn), hay (b) thêm bảng/field ánh xạ nhân viên↔tòa/khu vực (cần thiết kế schema mới, không nhỏ). Khuyến nghị: bắt đầu bằng (a) cho toàn bộ Giai đoạn 2, để lại (b) cho cải tiến sau nếu số lượng staff/tòa tăng.
2. **Field `assignee` cho SupportMaintenanceRequest** (1.3): cần quyết định có đáng thêm cho đồ án/thời gian còn lại hay không, hay tạm chấp nhận ALL_STAFF cho `REOPENED`.
3. **`RegistrationStatus.PAID` không persist thật** — đây là bug nghiệp vụ có từ trước, không phải do thiếu notify. Cần quyết định: sửa luôn trong lúc thêm notify (rủi ro đụng vào logic cũ) hay chỉ thêm notify cho transition THỰC TẾ xảy ra (PENDING_PAYMENT→APPROVED trực tiếp) và bỏ qua transition PAID "ảo".
4. **eventId cho transition lazy (lazy-sync qua GET)**: cần xác nhận lại 1 lần nữa bằng test thực tế rằng nhiều GET đồng thời đúng lúc transition xảy ra không tạo race condition tạo 2 Notify khác nội dung (ví dụ nếu `syncSettlement()` không hoàn toàn atomic ở mức DB-row-lock) — lý thuyết đã đúng nhờ Mongo unique index, nhưng PostgreSQL side (update `request.setStatus(...)`) có thể bị lost-update nếu không có `@Version`/pessimistic lock — **cần kiểm tra riêng `RoomTransferRequest`/`RoomCheckoutRequest`/`SupportMaintenanceRequest` có `@Version` hay không** (chưa được audit trong các báo cáo trên — đánh dấu "chưa thể xác minh", cần đọc lại các entity này).
5. **Outbox pattern**: theo doc gốc gợi ý nhưng dựa trên kiến trúc hiện tại (Postgres cho nghiệp vụ, Mongo cho notify, không transaction chung), khuyến nghị **KHÔNG cần outbox riêng** — pattern AFTER_COMMIT (`TransactionSynchronizationManager`) đã đủ để đảm bảo "chỉ gửi notify khi nghiệp vụ Postgres đã chắc chắn commit", và idempotency ở tầng Mongo đã xử lý retry. Outbox chỉ cần thiết nếu sau này thêm message queue (Kafka) giữa 2 hệ thống khác service — hiện tại là monolith nên chưa cần.

**Rủi ro cần theo dõi khi triển khai:**
- Thêm scheduler mới (Registration EXPIRE, RoomTransfer EXPIRE) có thể tạo tải DB nếu không query hiệu quả — nên dùng cùng mẫu `RoomCheckoutScheduler` (query theo status + điều kiện ngày, batch nhỏ).
- B4 (lỗi 1 recipient làm hỏng toàn bộ vòng lặp socket) sẽ bị khuếch đại khi số lượng notify nghiệp vụ tăng (4 luồng mới) — nên sửa `NotifyService.distribute()` thêm try/catch per-recipient TRƯỚC KHI mở rộng mạnh, để tránh 1 lỗi nhỏ chặn toàn bộ thông báo của 1 sự kiện.
- B9 (string-matching building/floor/room) sẽ ảnh hưởng tới audience BUILDINGS/FLOORS/ROOMS dùng trong Announcement — không trực tiếp ảnh hưởng 4 luồng nghiệp vụ (vì các luồng đó target theo `USERS`/ID cụ thể, không qua audience theo khu vực).

**Điểm chưa thể xác minh (cần môi trường chạy hoặc đọc thêm, không đoán):**
- Hành vi thực tế nhiều tab/nhiều kết nối WS đồng thời tới server (giới hạn connection, có kick session cũ không) — cần test runtime.
- Backend Spring có enforce JWT expiry trên session WS **đang mở** hay chỉ tại CONNECT — đã xác nhận KHÔNG có listener nào re-check, nhưng hành vi chính xác khi broker tự đóng connection (nếu có timeout nội tại nào khác) cần test thực tế.
- `eventId` cho luồng IoT được dịch vụ AI/rule-engine NGOÀI repo sinh ra theo quy tắc nào (1 eventId/đợt sự cố hay 1/mỗi lần đọc sensor) — nằm ngoài 2 repo được audit, cần hỏi/xem code dịch vụ đó.
- `@Version`/pessimistic locking trên `RoomTransferRequest`/`RoomCheckoutRequest`/`SupportMaintenanceRequest` entity (liên quan mục quyết định #4 trên) — chưa đọc trực tiếp các file entity này trong audit, cần đọc bổ sung trước khi code Giai đoạn 2.
- Độ chính xác timestamp của `ResidencyRecord.effectiveDate` (Date hay DateTime) — ảnh hưởng edge-case "chuyển phòng cùng ngày" đã nêu ở B25, chưa đọc entity `ResidencyRecord.java` trực tiếp.
