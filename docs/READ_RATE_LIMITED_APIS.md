# Danh sách API lấy danh sách đã áp dụng Redis rate limit

Ngày cập nhật: 31/10/2026.

## Phạm vi đang áp dụng

- **81 method Controller / 88 URL**, bao gồm alias, trong module `smart-dormitory-management-system-server`.
- Tất cả API trong bảng hiện dùng **POST** theo hợp đồng hiện có; “lấy danh sách” là chức năng nghiệp vụ, không phải yêu cầu đổi sang GET.
- Mỗi userId + HTTP method + key API được chấp nhận tối đa **5 request trong bất kỳ 2 giây nào** khi Redis hoạt động.
- Alias có cùng key dùng chung hạn mức. ID, bộ lọc, body, query và số trang không tạo quota mới.
- Bao gồm các API server chuyển tiếp sang IoT/AI. Kiểm tra tại server trước Controller nên request bị chặn không gọi service phía sau. Không sửa code của hai module IoT và AI.
- Gồm danh sách trực tiếp, phân trang, lookup/filter options, báo cáo có tập rows và chuỗi số liệu IoT/AI.
- Không áp dụng cho API chi tiết đơn lẻ, thống kê tổng đơn lẻ, cấu hình, login/refresh, API ghi, upload/import/export file hoặc endpoint nội bộ nhận dữ liệu từ thiết bị/service. Ví dụ upload batch và initialize-many trả List nhưng thực hiện ghi nên không được đánh dấu.

Context path chung: `/api/sdms/v1`. Các route trong bảng chưa bao gồm context path này.

## Danh mục đầy đủ

| # | HTTP | Route trên server | Key dùng chung cho alias | Controller#method |
| --- | --- | --- | --- | --- |
| 1 | POST | `/chat-ai/conversations` | `chatAi.getConversations` | `ChatAiController#getConversations` |
| 2 | POST | `/chat-ai/conversations/messages` | `chatAi.getConversationMessages` | `ChatAiController#getConversationMessages` |
| 3 | POST | `/management/access-control/audit-logs/search` | `accessControlAuditLog.search` | `AccessControlAuditLogController#search` |
| 4 | POST | `/management/access-control/permissions/search` | `accessControl.getPermissions` | `AccessControlController#getPermissions` |
| 5 | POST | `/management/access-control/roles/search` | `accessControl.getRoles` | `AccessControlController#getRoles` |
| 6 | POST | `/management/access-control/users/employees/search` | `accessControl.getEmployeeUsers` | `AccessControlController#getEmployeeUsers` |
| 7 | POST | `/management/access-control/users/students/search` | `accessControl.getStudentUsers` | `AccessControlController#getStudentUsers` |
| 8 | POST | `/management/ai/anomaly-models/jobs` | `aiAnomalyModel.listJobs` | `AiAnomalyModelController#listJobs` |
| 9 | POST | `/management/ai/anomaly-models/test-sets` | `aiAnomalyModel.getTestSets` | `AiAnomalyModelController#getTestSets` |
| 10 | POST | `/management/ai/anomaly-models/test-sets/series` | `aiAnomalyModel.getTestSeries` | `AiAnomalyModelController#getTestSeries` |
| 11 | POST | `/management/announcements/search` | `announcement.getAll` | `AnnouncementController#getAll` |
| 12 | POST | `/management/announcements/{id}/deliveries` | `announcement.getDeliveries` | `AnnouncementController#getDeliveries` |
| 13 | POST | `/management/announcements/{id}/recipients` | `announcement.getRecipients` | `AnnouncementController#getRecipients` |
| 14 | POST | `/management/assets/maintenance-history/searchRequest` | `asset.getMaintenanceHistory` | `AssetController#getMaintenanceHistory` |
| 15 | POST | `/management/assets/search` | `asset.searchAssets` | `AssetController#searchAssets` |
| 16 | POST | `/management/assets/searchRequest` | `asset.searchAssets` | `AssetController#searchAssets` |
| 17 | POST | `/management/audit-logs/search` | `auditLog.getLatest` | `AuditLogController#getLatest` |
| 18 | POST | `/management/bills/search` | `bill.search` | `BillController#search` |
| 19 | POST | `/management/buildings/searchRequest` | `building.getBuildings` | `BuildingController#getBuildings` |
| 20 | POST | `/management/employees/search` | `employee.getEmployees` | `EmployeeController#getEmployees` |
| 21 | POST | `/management/floors/searchRequest` | `floor.getFloors` | `FloorController#getFloors` |
| 22 | POST | `/management/iot-devices` | `iotDevice.getDevices` | `IotDeviceController#getDevices` |
| 23 | POST | `/management/iot-devices/list` | `iotDevice.getDevices` | `IotDeviceController#getDevices` |
| 24 | POST | `/management/iot-devices/search` | `iotDevice.getDevices` | `IotDeviceController#getDevices` |
| 25 | POST | `/management/iot-incidents/list` | `iotIncidentManagement.searchIncidentsPost` | `IotIncidentManagementController#searchIncidentsPost` |
| 26 | POST | `/management/iot-incidents/search` | `iotIncidentManagement.searchIncidentsPost` | `IotIncidentManagementController#searchIncidentsPost` |
| 27 | POST | `/management/maintenance-requests/search` | `supportMaintenanceRequest.search` | `SupportMaintenanceRequestController#search` |
| 28 | POST | `/management/notifications/targets/search` | `managementNotify.searchTargets` | `ManagementNotifyController#searchTargets` |
| 29 | POST | `/management/payments/filter-options` | `paymentLedger.filterOptions` | `PaymentLedgerController#filterOptions` |
| 30 | POST | `/management/payments/receivables/search` | `paymentLedger.searchReceivables` | `PaymentLedgerController#searchReceivables` |
| 31 | POST | `/management/payments/sepay-transactions/search` | `sepayReconciliation.search` | `SepayReconciliationController#search` |
| 32 | POST | `/management/payments/transactions/search` | `paymentLedger.searchTransactions` | `PaymentLedgerController#searchTransactions` |
| 33 | POST | `/management/refund-logs/search` | `refundLog.search` | `RefundLogController#search` |
| 34 | POST | `/management/registration-campaigns/search` | `registrationCampaign.search` | `RegistrationCampaignController#search` |
| 35 | POST | `/management/registrations/representatives/options` | `registrationRepresentative.options` | `RegistrationRepresentativeController#options` |
| 36 | POST | `/management/registrations/representatives/search` | `registrationRepresentative.search` | `RegistrationRepresentativeController#search` |
| 37 | POST | `/management/registrations/search` | `registration.search` | `RegistrationController#search` |
| 38 | POST | `/management/regulations/categories/search` | `regulation.categories` | `RegulationController#categories` |
| 39 | POST | `/management/regulations/search` | `regulation.list` | `RegulationController#list` |
| 40 | POST | `/management/reports/debts` | `report.debts` | `ReportController#debts` |
| 41 | POST | `/management/reports/occupancy` | `report.occupancy` | `ReportController#occupancy` |
| 42 | POST | `/management/reports/revenue` | `report.revenue` | `ReportController#revenue` |
| 43 | POST | `/management/reports/rooms` | `report.rooms` | `ReportController#rooms` |
| 44 | POST | `/management/reports/utilities` | `utilityReport.report` | `UtilityReportController#report` |
| 45 | POST | `/management/residency-records/search` | `residencyRecord.getResidencyRecords` | `ResidencyRecordController#getResidencyRecords` |
| 46 | POST | `/management/room-checkout-requests/asset-checklist` | `roomCheckoutRequest.getAssetChecklist` | `RoomCheckoutRequestController#getAssetChecklist` |
| 47 | POST | `/management/room-checkout-requests/search` | `roomCheckoutRequest.search` | `RoomCheckoutRequestController#search` |
| 48 | POST | `/management/room-transfer-requests/asset-checklist` | `roomTransferRequest.getAssetChecklist` | `RoomTransferRequestController#getAssetChecklist` |
| 49 | POST | `/management/room-transfer-requests/search` | `roomTransferRequest.search` | `RoomTransferRequestController#search` |
| 50 | POST | `/management/room-utilities/closing-status` | `roomUtilityManagement.closingStatus` | `RoomUtilityManagementController#closingStatus` |
| 51 | POST | `/management/room-utilities/discipline-proposals` | `roomUtilityManagement.disciplineProposals` | `RoomUtilityManagementController#disciplineProposals` |
| 52 | POST | `/management/room-utilities/history` | `roomUtilityManagement.history` | `RoomUtilityManagementController#history` |
| 53 | POST | `/management/room-utilities/reports` | `roomUtilityManagement.reports` | `RoomUtilityManagementController#reports` |
| 54 | POST | `/management/room-utilities/reports/pending` | `roomUtilityManagement.pendingReports` | `RoomUtilityManagementController#pendingReports` |
| 55 | POST | `/management/room-utilities/rooms` | `roomUtilityManagement.rooms` | `RoomUtilityManagementController#rooms` |
| 56 | POST | `/management/room-utilities/search` | `roomUtilityManagement.search` | `RoomUtilityManagementController#search` |
| 57 | POST | `/management/room-utilities/violations` | `roomUtilityManagement.violations` | `RoomUtilityManagementController#violations` |
| 58 | POST | `/management/rooms/residents` | `room.getRoomResidents` | `RoomController#getRoomResidents` |
| 59 | POST | `/management/rooms/search` | `room.searchRooms` | `RoomController#searchRooms` |
| 60 | POST | `/management/rooms/searchRequest` | `room.searchRooms` | `RoomController#searchRooms` |
| 61 | POST | `/management/students/search` | `student.searchStudents` | `StudentController#searchStudents` |
| 62 | POST | `/management/students/searchRequest` | `student.searchStudents` | `StudentController#searchStudents` |
| 63 | POST | `/management/utilities/analytics` | `utilityManagement.getAnalytics` | `UtilityManagementController#getAnalytics` |
| 64 | POST | `/management/utilities/rooms` | `utilityManagement.getRooms` | `UtilityManagementController#getRooms` |
| 65 | POST | `/management/utilities/rooms/list` | `utilityManagement.getRooms` | `UtilityManagementController#getRooms` |
| 66 | POST | `/management/utilities/rooms/page` | `utilityManagement.getRoomPage` | `UtilityManagementController#getRoomPage` |
| 67 | POST | `/management/utility-tariffs/billing-schedule/search` | `roomUtilitySchedule.search` | `RoomUtilityScheduleController#search` |
| 68 | POST | `/management/utility-tariffs/search` | `utilityTariff.search` | `UtilityTariffController#search` |
| 69 | POST | `/notifications` | `notify.getMine` | `NotifyController#getMine` |
| 70 | POST | `/student/bills/search` | `studentBill.getBills` | `StudentBillController#getBills` |
| 71 | POST | `/student/debts/search` | `studentDebt.search` | `StudentDebtController#search` |
| 72 | POST | `/student/facilities/buildings/searchRequest` | `studentFacility.getBuildings` | `StudentFacilityController#getBuildings` |
| 73 | POST | `/student/facilities/floors/searchRequest` | `studentFacility.getFloors` | `StudentFacilityController#getFloors` |
| 74 | POST | `/student/facilities/rooms/searchRequest` | `studentFacility.getRooms` | `StudentFacilityController#getRooms` |
| 75 | POST | `/student/maintenance-requests/search` | `studentMaintenanceRequest.getRequests` | `StudentMaintenanceRequestController#getRequests` |
| 76 | POST | `/student/registration-campaigns/current` | `studentRegistrationCampaign.current` | `StudentRegistrationCampaignController#current` |
| 77 | POST | `/student/registrations/availability` | `studentRegistration.availability` | `StudentRegistrationController#availability` |
| 78 | POST | `/student/requests/search` | `studentRequests.getMine` | `StudentRequestsController#getMine` |
| 79 | POST | `/student/room-checkout-requests/search` | `studentRoomCheckoutRequest.getRequests` | `StudentRoomCheckoutRequestController#getRequests` |
| 80 | POST | `/student/room-transfer-requests/search` | `studentRoomTransferRequest.getRequests` | `StudentRoomTransferRequestController#getRequests` |
| 81 | POST | `/student/room-utilities/history` | `studentRoomUtility.history` | `StudentRoomUtilityController#history` |
| 82 | POST | `/student/room-utilities/reports` | `studentRoomUtility.reports` | `StudentRoomUtilityController#reports` |
| 83 | POST | `/student/room-utilities/search` | `studentRoomUtility.search` | `StudentRoomUtilityController#search` |
| 84 | POST | `/student/room-utilities/violations` | `studentRoomUtility.violations` | `StudentRoomUtilityController#violations` |
| 85 | POST | `/student/utilities` | `studentUtilities.getMyUtilities` | `StudentUtilitiesController#getMyUtilities` |

## Chạy Redis

Chạy Redis và collector trên máy local bằng cấu hình chung tại [OBSERVABILITY.md](OBSERVABILITY.md):

```powershell
docker compose -f compose.observability-local.yaml up -d --build
```

Mặc định backend kết nối localhost:6379. Redis local chỉ publish trên loopback. Nếu đổi `SDMS_REDIS_LOCAL_PORT`, đặt `REDIS_PORT` của backend tương ứng.

Deploy bằng compose.yaml hiện có sẽ thêm Redis trên mạng nội bộ và chờ Redis healthy trước khi chạy backend. Không publish 6379 trong cấu hình deploy. Redis trong Compose này là store tạm cho rate limit, không bật persistence; nếu Redis bị restart thì quota ngắn hạn có thể reset.

Biến môi trường:

| Biến | Mặc định | Ý nghĩa |
| --- | --- | --- |
| READ_RATE_LIMIT_ENABLED | true | Bật bộ giới hạn cho các method được đánh dấu |
| READ_RATE_LIMIT_KEY_PREFIX | sdms:local:read-rate-limit:v1:; profile prod dùng sdms:prod:read-rate-limit:v1: | Namespace; các backend cùng môi trường phải dùng cùng giá trị |
| REDIS_HOST / REDIS_PORT | localhost / 6379; Compose đặt redis / 6379 | Kết nối Redis |
| REDIS_USERNAME / REDIS_PASSWORD | rỗng | Xác thực Redis ngoài nếu có |
| REDIS_SSL_ENABLED | false | Bật TLS khi Redis ngoài yêu cầu |
| REDIS_CONNECT_TIMEOUT / REDIS_COMMAND_TIMEOUT | 300ms | Timeout ngắn trên request path; điều chỉnh theo latency thực tế |

Compose hiện gán host/port cho Redis nội bộ. Khi dùng Redis ngoài cần override cả environment của service backend và dependency Redis trong Compose; không chỉ sửa host trong env_file.

Nếu chưa có Redis trong môi trường phát triển, có thể chủ động tắt bằng `READ_RATE_LIMIT_ENABLED=false`; lúc đó các API vẫn hoạt động nhưng không có bảo đảm hạn mức. Không có fallback RAM tự động.

## Hợp đồng phản hồi

- Hết lượt: HTTP 429, code `RATE_LIMIT_EXCEEDED`, header `Retry-After` là số giây còn chờ làm tròn lên; response giữ cấu trúc ApiErrorResponse hiện có.
- Redis lỗi/timeout: HTTP 503, code `READ_RATE_LIMIT_UNAVAILABLE`. API ngoài danh sách không gọi Redis cho bước kiểm tra này.
- Token thiếu/không hợp lệ tiếp tục trả 401; quyền URL được Spring Security kiểm tra trước interceptor; quyền tại method vẫn được kiểm tra trước khi thực hiện nghiệp vụ.
- Request đã được bộ giới hạn chấp nhận vẫn tiêu thụ lượt nếu sau đó validation, phân quyền method hoặc nghiệp vụ trả lỗi. Request bị 429 không kéo dài TTL.
- Async/error redispatch không trừ lượt lần hai. CORS expose Retry-After để client có thể đọc.
- Bộ giới hạn chỉ ở server. Frontend đã bổ sung metadata lỗi/giữ phiên và UI giám sát; không sửa source IoT/AI. Chi tiết tại [OBSERVABILITY.md](OBSERVABILITY.md).

## Cấu hình thêm hoặc bỏ API

Gắn hoặc bỏ `@ReadRateLimit(key = "api.key")` trên method Controller. Có thể override maxRequests/windowSeconds. Mỗi method có key riêng; các alias của cùng method dùng chung key. Cấu hình key trùng giữa các method hoặc hạn mức không hợp lệ sẽ bị từ chối khi khởi động.

Đồng bộ danh mục này, `src/test/resources/read-rate-limited-apis.tsv` và snapshot hợp đồng API khi thay đổi phạm vi. Test inventory rà soát trực tiếp metadata Controller và sẽ báo lỗi khi một endpoint trả List/PageResponse mới chưa được phân loại.

## Kiểm thử độc lập

Không chạy test bằng application.properties/.env thật. Các test rate limit dưới đây không khởi động database ứng dụng; API regression tests dùng cấu hình H2 tách biệt hiện có.

```powershell
.\mvnw.cmd '-Dtest=ReadRateLimitInventoryTests,ReadRateLimitWebTests,RedisReadRateLimiterTests' test
```

Để chạy test Lua/concurrency trên Redis riêng ở loopback, cung cấp port test một cách tường minh:

```powershell
.\mvnw.cmd '-Dtest=RedisReadRateLimiterIntegrationTests' '-Drate.limit.test.redis.port=16379' test
```

Test Redis chỉ tạo key prefix test ngẫu nhiên, không FLUSHDB/FLUSHALL. Test tích hợp được skip nếu không cung cấp port. Tốt nhất dùng Redis container test riêng rồi dừng sau khi kiểm tra.

## Log và metrics hiện có

- `read_rate_limit.requests`: counter theo api, method, outcome allowed/blocked/unavailable.
- `read_rate_limit.duration`: thời gian gọi Redis theo api và method. Không gắn userId vào label metric.
- WARN khi chuyển sang trạng thái Redis unavailable; INFO khi có request xác nhận phục hồi; DEBUG cho quyết định blocked nếu bật logger của package ratelimit.
- Đã có hai collection log MongoDB, Fluentd collector và UI ADMIN tại /settings/observability. Ba API chẩn đoán POST /management/observability/** không gắn limiter Redis để vẫn xem lịch sử khi Redis lỗi; có kiểm tra ADMIN, thời gian và giới hạn query riêng. Hướng dẫn local/deploy và giới hạn lưu log tại [OBSERVABILITY.md](OBSERVABILITY.md).

## Bổ sung quản lý giá phòng 31/10/2026

| HTTP | Route | Key | Handler |
|---|---|---|---|
| POST | `/management/room-types/search` | `roomType.search` | RoomTypeController#search |
| POST | `/management/room-types/price/history/search` | `roomType.priceHistory` | RoomTypeController#history |
| POST | `/student/room-types/search` | `studentRoomType.search` | StudentRoomTypeController#search |
