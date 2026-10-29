# Kế hoạch rate limit bằng Redis cho các API đọc được chỉ định

Ngày cập nhật: 29/10/2026.

Trạng thái: đã triển khai bộ giới hạn tại server cho 78 method / 85 URL lấy danh sách, bao gồm API server lấy dữ liệu từ IoT/AI; chưa deploy lên môi trường chạy thật. Đã triển khai API giám sát, collector Redis → MongoDB và UI ADMIN hai tab ở frontend; đã kiểm thử cô lập, chưa deploy lên VM thật.

## 1. Phạm vi đã thống nhất

- Phạm vi hiện tại đã được người dùng chọn: tất cả API lấy danh sách/phân trang ở server, được đánh dấu rõ bằng annotation trên method Controller. Bao gồm lookup, filter options, báo cáo dạng bảng và chuỗi số liệu.
- API đọc có thể dùng HTTP POST theo quy chuẩn hiện tại của project.
- Method không có annotation không tham gia bộ giới hạn này.
- Mặc định tối đa 5 request được chấp nhận trong bất kỳ cửa sổ trượt 2 giây nào.
- Bộ đếm tách theo userId, HTTP method và API; web/mobile của cùng tài khoản dùng chung hạn mức.
- Redis dùng chung giữa các backend instance, tự hết hạn trạng thái không còn cần thiết.
- Vượt hạn mức trả 429 Too Many Requests kèm Retry-After.
- Màn hình quản trị hiển thị cả hai nhóm: sự kiện giới hạn API và log vận hành Redis. Đây là phần mở rộng được người dùng chọn sau khi lập plan ban đầu.

Bộ giới hạn chỉ được triển khai trong module smart-dormitory-management-system-server; frontend bổ sung UX lỗi và màn hình giám sát. API danh sách ở server có gọi sang IoT/AI vẫn được kiểm tra tại server trước khi gọi upstream; không thêm bộ giới hạn hoặc thay đổi source của hai service IoT và AI. Không mở rộng sang login, refresh token, API chi tiết đơn lẻ, thống kê tổng đơn lẻ, thêm/sửa/xóa, giữ giường, khởi tạo thanh toán, upload/import/export file, gửi tin AI hoặc endpoint nội bộ/thiết bị và webhook.

Đợt triển khai đầy đủ gồm backend, frontend web, Redis/collector Compose, collection log và tài liệu/test. Mô hình deploy đã chốt: Google Compute Engine / VM chạy Docker Compose; Redis nội bộ không publish 6379, credentials Redis để trống theo cấu hình hiện tại. Xem hướng dẫn cụ thể tại [OBSERVABILITY.md](OBSERVABILITY.md).

## 2. Cách chỉ định API

Tạo annotation @ReadRateLimit, chỉ cho phép gắn ở mức method, với các thuộc tính:

- key: định danh API ổn định và duy nhất.
- maxRequests: mặc định 5.
- windowSeconds: mặc định 2.

Ví dụ đã áp dụng:

```java
@PostMapping({"/searchRequest", "/search"})
@ReadRateLimit(key = "room.searchRooms")
public ResponseEntity<PageResponse<RoomResponse>> searchRooms(...) {
    // Logic hiện có.
}
```

Ví dụ cấu hình riêng:

```java
@ReadRateLimit(key = "dashboard.overview", maxRequests = 10, windowSeconds = 2)
```

Project hiện có các alias như /management/rooms/searchRequest và /management/rooms/search cùng trỏ tới searchRooms. Hai alias của cùng một API phải dùng chung key để tránh nhân đôi hạn mức khi đổi URL.

Các giá trị body, ID đối tượng, từ khóa, bộ lọc và số trang không tạo bộ đếm mới. Hai API khác nhau có key khác nhau. Kiểm tra cấu hình annotation khi khởi động để phát hiện hạn mức không hợp lệ hoặc key trùng ngoài ý muốn.

## 3. Danh sách API đã chốt và áp dụng

Đã rà soát Controller và các dạng kết quả trả về: **78 method, 85 URL tính cả alias, trong 45 Controller**. Danh mục đầy đủ và hướng dẫn chạy được lưu tại [READ_RATE_LIMITED_APIS.md](READ_RATE_LIMITED_APIS.md); manifest kiểm thử đối chiếu trực tiếp với annotation nằm ở src/test/resources/read-rate-limited-apis.tsv.

Các đường dẫn bên dưới là ví dụ trong danh mục đã áp dụng, không bao gồm context path /api/sdms/v1. Mặc định mọi API trong danh mục dùng 5 request/2 giây.

| HTTP method | Route | Chức năng | Key đang dùng |
| --- | --- | --- | --- |
| POST | /management/rooms/search và /management/rooms/searchRequest | Tìm kiếm, phân trang phòng | room.searchRooms |
| POST | /management/rooms/residents | Sinh viên trong phòng | room.getRoomResidents |
| POST | /management/students/search và /management/students/searchRequest | Danh sách sinh viên | student.searchStudents |
| POST | /notifications | Danh sách thông báo | notify.getMine |
| POST | /chat-ai/conversations | Danh sách cuộc trò chuyện | chatAi.getConversations |
| POST | /chat-ai/conversations/messages | Lịch sử trong cuộc trò chuyện | chatAi.getConversationMessages |
| POST | /management/utilities/rooms và /management/utilities/rooms/list | Danh sách phòng điện nước từ IoT, chặn tại server | utilityManagement.getRooms |
| POST | /management/ai/anomaly-models/jobs | Danh sách job từ AI, chặn tại server | aiAnomalyModel.listJobs |
| POST | /student/registration-campaigns/current | Các đợt sinh viên được đăng ký | studentRegistrationCampaign.current |

Đã tách các method trả List nhưng thực hiện ghi như uploadBatch và initializeMany ra khỏi phạm vi. Các API detail/profile, count/summary hoặc cấu hình đơn lẻ không tự động bị giới hạn chỉ vì response có một collection lồng bên trong. Các API báo cáo/chuỗi số liệu/danh sách đợt đăng ký được phân loại theo chức năng thực tế, không chỉ dựa vào tên method hoặc kiểu trả về Java.

Request bị chặn tại server không đi tới Controller và không gọi IoT/AI. Annotation có key ổn định giúp các alias chia sẻ bộ đếm. Không đổi HTTP method/route, payload hoặc phân quyền nghiệp vụ hiện có.

## 4. Luồng backend

```text
Spring Security xác thực JWT và kiểm tra quyền theo URL
  -> Spring MVC xác định HandlerMethod
  -> ReadRateLimitInterceptor đọc annotation
       -> Không có annotation hoặc feature đang tắt: tiếp tục
       -> Có annotation: lấy userId đã xác thực và gọi Redis
            -> Còn lượt: tiếp tục
            -> Hết lượt: trả 429 và Retry-After
            -> Redis lỗi: trả 503 sau timeout ngắn
  -> Kiểm tra quyền @PreAuthorize của method
  -> Controller và service hiện có
```

Chi tiết tích hợp:

- JwtAuthenticationFilter đã được cập nhật để dùng AuthenticatedUserPrincipal chứa userId và username từ User đã có; getName() tiếp tục trả username để tương thích các nơi đang sử dụng.
- Không truy vấn thêm DB chỉ để lấy userId cho bộ giới hạn.
- Không lấy userId từ body, query hoặc header do client tự khai.
- Interceptor chỉ xử lý HandlerMethod được đánh dấu; bỏ qua OPTIONS, ERROR và ASYNC redispatch. Một HTTP request chỉ tiêu thụ một lượt, kể cả Controller có xử lý async.
- Spring Security tiếp tục chịu trách nhiệm xác thực và phân quyền. Bộ giới hạn không thay thế @PreAuthorize.
- Kiểm tra quyền tại method vẫn chạy khi request được cho qua interceptor. Request đã chạm bộ giới hạn vẫn tiêu thụ lượt nếu Controller sau đó trả validation error hoặc bị từ chối bởi @PreAuthorize; không hoàn lại lượt.

## 5. Thuật toán Redis

Dùng Spring Data Redis và một Lua script sliding window log, không dùng bộ đếm fixed window.

Key đang dùng:

```text
sdms:<environment>:read-rate-limit:v1:<userId>:<HTTP-method>:<apiKey>
```

Mỗi lần kiểm tra thực hiện trong một lần gọi script:

1. Lấy thời gian từ Redis TIME, thống nhất giữa các backend.
2. Xóa các phần tử có timestamp nằm ngoài cửa sổ hiện tại.
3. Đếm các request còn trong cửa sổ.
4. Nếu đã đủ hạn mức, trả thời gian còn lại tính từ timestamp cũ nhất.
5. Nếu còn lượt, thêm request với member duy nhất và đặt lại TTL bằng độ dài cửa sổ.

Yêu cầu triển khai:

- Thực hiện toàn bộ thao tác đọc, kiểm tra và cập nhật trong cùng Lua script để tránh race condition.
- Member của mỗi request phải duy nhất; timestamp đơn thuần không đủ vì nhiều request có thể đến cùng thời điểm.
- Chỉ thêm timestamp của request được bộ giới hạn cho qua; request bị chặn không kéo dài TTL.
- Trạng thái không có request mới được chấp nhận sẽ tự hết hạn; không cần scheduler cleanup trong Java.
- Retry-After là số giây chờ được làm tròn lên, tối thiểu 1 khi trả 429. Đây là thời gian chờ dự kiến; request khác của cùng tài khoản vẫn có thể tiêu thụ lượt trước khi client thử lại.

## 6. Hợp đồng lỗi và frontend

Phản hồi 429 sử dụng cấu trúc ApiErrorResponse hiện có:

```http
HTTP/1.1 429 Too Many Requests
Content-Type: application/json
Retry-After: 2
```

```json
{
  "timestamp": "2026-10-29T00:00:00Z",
  "status": 429,
  "error": "Too Many Requests",
  "message": "Bạn tải dữ liệu quá nhanh. Vui lòng thử lại sau 2 giây.",
  "path": "/api/sdms/v1/management/rooms/search",
  "code": "RATE_LIMIT_EXCEEDED"
}
```

Giá trị thời gian và số giây trong ví dụ chỉ mang tính minh họa; khi chạy phải lấy kết quả thực tế.

Frontend:

- Expose Retry-After trong cấu hình CORS của backend.
- Bổ sung retryAfterSeconds vào kiểu ApiError và đọc header trong HTTP client dùng chung.
- Giữ dữ liệu đang hiển thị khi gặp 429, thông báo thời gian chờ và kết thúc trạng thái loading đúng cách.
- Polling của API thuộc danh sách được chọn phải hoãn lần gọi tiếp theo theo Retry-After. Không thêm retry tự động cho tất cả POST.
- Rà soát luồng tìm kiếm thuộc phạm vi để debounce hoặc hủy request cũ khi cần; request đã tới backend vẫn tính vào hạn mức.
- Sửa nhánh catch trong luồng refresh của HTTP client: lỗi 429, 503 hoặc mạng trong quá trình refresh/gửi lại request không được làm mất phiên đăng nhập. Chỉ xóa phiên khi xác định thông tin xác thực không còn hợp lệ.
- Web và mobile sử dụng cùng hợp đồng HTTP; không thay đổi API nghiệp vụ đang deploy.

## 7. Redis lỗi và vận hành

Giữ chính sách giới hạn chặt đã đề xuất:

- Khi Redis lỗi hoặc timeout, API được đánh dấu trả 503 với mã READ_RATE_LIMIT_UNAVAILABLE; không trả 429 giả.
- Không tự chuyển sang bộ đếm RAM vì sẽ làm sai hạn mức chung giữa các backend.
- API ngoài phạm vi không gọi Redis để kiểm tra hạn mức.
- Cấu hình timeout ngắn, dự kiến 300 ms trong cùng mạng nội bộ, và kiểm chứng bằng đo latency thực tế. Không retry vô hạn trên request path.
- Có feature flag để vận hành chủ động tắt bộ giới hạn khi cần; việc tắt nghĩa là tạm bỏ kiểm tra hạn mức và phải được ghi nhận rõ.

Triển khai:

- Thêm Redis vào compose.yaml hiện có; chỉ backend truy cập qua mạng nội bộ, không publish 6379 ra Internet.
- Cung cấp cấu hình local riêng nếu backend chạy ngoài Docker; chỉ bind cổng Redis local trên loopback.
- Hỗ trợ Redis ngoài bằng biến môi trường, authentication và TLS khi môi trường yêu cầu.
- Cấu hình namespace theo môi trường; không trộn key dev, test và production.
- Đặt giới hạn bộ nhớ và tránh chính sách tự đẩy key rate limit ra trước TTL. Redis hết bộ nhớ được xử lý như lỗi dependency thay vì âm thầm reset quota.
- Không dùng dữ liệu rate limit ngắn hạn làm dữ liệu nghiệp vụ. Backend restart không làm mất quota đang có trong Redis; Redis restart/failover mất dữ liệu có thể reset quota ngắn hạn và phải ghi rõ giới hạn này.
- Health/liveness không được tạo vòng restart backend chỉ vì Redis tạm lỗi. Kiểm tra health/readiness Redis phải phù hợp với trạng thái feature flag.
- Theo dõi số lượt cho qua, bị chặn, lỗi Redis và latency; không gắn userId vào label metric, không log từng request bị chặn.

### Xem log và chẩn đoán

Sau khi triển khai service Redis trong Compose, cung cấp các lệnh vận hành sau trong tài liệu deploy:

```powershell
# Log vận hành Redis: khởi động, restart, cảnh báo và lỗi server.
docker compose logs --follow --tail=100 redis

# Các lệnh vượt ngưỡng thực thi chậm đã cấu hình trong Redis.
docker compose exec redis redis-cli SLOWLOG GET 20

# Lệnh Redis đang được xử lý trực tiếp; chỉ dùng ngắn hạn khi debug.
docker compose exec redis redis-cli MONITOR

# Log quyết định rate limit và lỗi kết nối được backend ghi nhận.
docker compose logs --follow --tail=100 backend
```

- Đây là lệnh dự kiến khi service tên redis đã được triển khai; compose.yaml hiện tại chưa có service này. Nếu Redis bật authentication, redis-cli cần dùng cơ chế xác thực tương ứng, không ghi credential vào tài liệu hoặc log.
- Log server Redis không mặc định ghi lịch sử mọi command hoặc quyết định API nào bị 429. SLOWLOG chỉ ghi command vượt ngưỡng thực thi; MONITOR là luồng trực tiếp, không phải lịch sử.
- MONITOR có thể làm giảm hiệu năng và hiển thị nội dung command. Chỉ dùng ngắn hạn trong môi trường phù hợp, không bật giám sát liên tục bằng MONITOR trên production.
- Log rate limit thuộc backend. Thiết kế event có apiKey, HTTP method, kết quả và requestId để đối chiếu; không log token hoặc body request. Chế độ debug có thể ghi chi tiết theo request trong thời gian giới hạn; production dùng sampling hoặc tổng hợp theo API và khoảng thời gian để tránh ngập log.
- Cấu hình log rotation cho Redis và backend; không xem Redis command log là audit log nghiệp vụ.

## 8. UI quản trị xem cả hai loại log

### 8.1. Phạm vi và nền tảng hiện có

Đã triển khai cả sự kiện rate limit và log vận hành Redis trên UI /settings/observability, chỉ ADMIN được truy cập. Có bản dịch Việt/Anh, bộ lọc nâng cao, phân trang server và responsive mobile.

Frontend đã có trang /settings/audit-logs trong nhóm Developer tools. Tái sử dụng cách bố trí bảng, bộ lọc, badge và trạng thái tải dữ liệu của trang này để làm trang Giám sát Redis & API với hai tab riêng. Không sửa hợp đồng của API audit đang được frontend sử dụng.

AuditLog hiện lưu MongoDB, chủ yếu phục vụ lịch sử nghiệp vụ và chỉ đọc 100 bản ghi gần nhất. Sự kiện vận hành cần collection và API riêng để có retention, phân trang và bộ lọc tại backend; không trộn vào lịch sử nghiệp vụ lâu dài hoặc dùng phương thức recordSuccess để ghi sự kiện bị từ chối.

### 8.2. Hai tab hiển thị

| Tab | Dữ liệu | Cột chính |
| --- | --- | --- |
| Giới hạn API | BLOCKED, REDIS_UNAVAILABLE, REDIS_RECOVERED | Thời điểm, API, HTTP method, userId tối thiểu cần thiết, loại sự kiện, số lượt tổng hợp, thời gian chờ, requestId mẫu |
| Log Redis | Log stdout/stderr của Redis: khởi động, shutdown, cảnh báo, lỗi server và thông báo vận hành khác | Thời điểm, môi trường, instance/container, mức log khi phân tích được, nội dung |

- Bộ lọc theo khoảng thời gian, API hoặc loại sự kiện ở tab API; mức log và instance ở tab Redis. Lọc, sắp xếp và phân trang thực hiện tại backend.
- Có nút Làm mới, thời điểm cập nhật cuối và chế độ tự cập nhật mỗi 10 giây khi tab đang hiển thị. Dừng polling khi ẩn trang, không cho các lần polling chồng nhau, backoff khi lỗi.
- Hiển thị rõ trạng thái đang tải, chưa có dữ liệu, không có quyền, lỗi nguồn log và lần thu log gần nhất. Không hiển thị màn hình trống như thể Redis không có lỗi khi collector đang ngừng hoạt động.
- Log được hiển thị dưới dạng text, không thực thi HTML có trong message. Giao diện không có ô chạy command Redis hoặc Docker tùy ý.
- Màn hình Log Redis là lịch sử log vận hành có thể tìm kiếm; không tự chạy MONITOR để làm nguồn dữ liệu. MONITOR và SLOWLOG vẫn là công cụ chẩn đoán riêng, không mặc định phát mọi command lên trình duyệt.

### 8.3. Nguồn dữ liệu và lưu trữ

```text
Quyết định rate limit ở backend
  -> Ghi sự kiện bất đồng bộ, có giới hạn hàng đợi
  -> MongoDB: rate_limit_events

stdout/stderr của container Redis
  -> Docker fluentd logging driver
  -> Fluentd collector + plugin MongoDB
  -> MongoDB: redis_server_logs

Hai collection MongoDB
  -> API quản trị có phân quyền
  -> UI Giám sát Redis & API
```

Chọn hướng thu log có collector riêng để ứng dụng Spring không cần quyền truy cập Docker daemon. Fluentd có MongoDB output plugin; image collector phải cài plugin tương ứng và kiểm chứng kết nối TLS/authentication với MongoDB hiện tại trước khi triển khai.

- Cấu hình logging driver chỉ cho container Redis thuộc phạm vi, không sửa logging driver toàn hệ thống. Docker daemon gửi log tới collector qua địa chỉ chỉ nghe trên loopback của host hoặc mạng vận hành được kiểm soát; không mở collector ra Internet.
- Dùng chế độ kết nối bất đồng bộ và buffer có giới hạn để collector lỗi không ngăn Redis khởi động hoặc chặn stdout. Collector có buffer trên đĩa với quota, retry/backoff và chính sách xử lý khi đầy được ghi rõ; đây không phải kênh đảm bảo không mất log.
- Giữ local log cache có rotation để tiếp tục chẩn đoán bằng docker compose logs khi cần. Kiểm chứng hành vi khi collector dừng, mất kết nối và khởi động lại.
- Backend và collector dùng chung MONGODB_URI hiện có; không cần cấu hình URI MongoDB riêng cho log. Khi deploy cần cấp quyền theo tài liệu; không mount Docker socket vào backend hoặc cấp quyền quản trị MongoDB cho collector.
- Redis counter vẫn ở Redis; lịch sử UI ở MongoDB để còn tra được khi key 2 giây đã hết hạn hoặc Redis đang lỗi.
- rate_limit_events chỉ lưu sự kiện bị chặn theo sampling/tổng hợp và thay đổi trạng thái dependency. Không lưu toàn bộ request được chấp nhận; các số đếm tổng hợp phải có khoảng thời gian và trạng thái đầy đủ/thiếu dữ liệu rõ ràng.
- redis_server_logs lưu log vận hành đã chuẩn hóa, có environment, instance, thời điểm thu và thời điểm xảy ra khi parse được. Không thu command stream MONITOR hoặc thông tin bí mật từ cấu hình container.
- Giới hạn độ dài message, chuẩn hóa và che thông tin nhạy cảm trước khi lưu/trả về. Không lưu token, mật khẩu, Redis URL có credential hoặc body request.
- Hai collection có retention đề xuất 7 ngày, index phục vụ bộ lọc và TTL trên trường BSON Date. TTL MongoDB chạy nền nên việc xóa có thể trễ; query API cũng lọc theo cửa sổ retention. Không thêm TTL vào collection audit_logs hiện có.
- Lỗi lưu sự kiện, MongoDB hoặc collector không được thay đổi quyết định rate limit đã tính. UI thông báo dữ liệu chưa cập nhật; không tự báo Redis đã phục hồi chỉ vì không nhận được log mới.

### 8.4. API và phân quyền

API đã triển khai, theo quy chuẩn POST của project:

| API | Mục đích |
| --- | --- |
| POST /management/observability/rate-limit-events/search | Tìm kiếm sự kiện rate limit có phân trang |
| POST /management/observability/redis-logs/search | Tìm kiếm log vận hành Redis có phân trang |
| POST /management/observability/status | Trạng thái lần kiểm tra/thu dữ liệu gần nhất và độ mới của nguồn log |

- Mặc định chỉ ADMIN được xem. Nếu cần mở cho nhân viên thì bổ sung quyền riêng và đồng bộ backend, route guard, menu frontend; không tự cấp chỉ vì nhân viên đã có quyền xem audit nghiệp vụ.
- Request có from, to, page, size và các bộ lọc được cho phép; mặc định khoảng 24 giờ gần nhất, size 20 và tối đa 500 theo Pagination dùng chung. Kiểm tra khoảng thời gian và danh sách sort field tại backend; không nhận truy vấn MongoDB hoặc đường dẫn file tùy ý từ client.
- Trả DTO chuyên biệt, phân trang tại backend; không tải toàn bộ log rồi lọc trong trình duyệt.
- API đọc lịch sử giám sát dùng MongoDB và không mặc định gắn @ReadRateLimit dựa trên Redis, để có thể xem sự cố lúc Redis đang lỗi. Các endpoint này vẫn cần xác thực, phân quyền và giới hạn query chặt chẽ.
- Phân biệt tình trạng Redis, collector và kho log; collector mất kết nối không đồng nghĩa Redis đang down. Trạng thái trả về có timestamp, độ mới và UNKNOWN khi không đủ dữ liệu.

## 9. Các thay đổi đã triển khai

Các đường dẫn class Java backend bên dưới tương đối với src/main/java/fit/se/smartdormitorymanagementsystemserver. Các đường dẫn khác tương đối với repository tương ứng. Đã triển khai các phần rate limit, observability, collector và frontend.

Backend:

- pom.xml: bổ sung Spring Data Redis theo dependency management của Spring Boot hiện tại.
- security/AuthenticatedUserPrincipal.java: thông tin userId và username của user đã xác thực.
- security/JwtAuthenticationFilter.java: sử dụng principal mới, giữ nguyên username và authorities hiện tại.
- ratelimit/ReadRateLimit.java: annotation cho từng method được chọn.
- ratelimit/ReadRateLimitProperties.java: feature flag, namespace và cấu hình liên quan.
- ratelimit/RedisReadRateLimiter.java: gọi Lua script và xử lý kết quả.
- ratelimit/ReadRateLimitInterceptor.java: nhận diện method được đánh dấu và trả quyết định giới hạn.
- config/ReadRateLimitWebConfig.java: đăng ký interceptor khi tính năng bật.
- src/main/resources/redis/read-rate-limit.lua: thuật toán sliding window nguyên tử.
- exception: xử lý lỗi 429/503 và giữ cấu trúc response thống nhất.
- security/SecurityConfig.java: expose Retry-After qua CORS.
- Chỉ các Controller được chọn: gắn @ReadRateLimit vào method cụ thể.
- application.properties, compose.yaml, .env.example, .env.production.example và tài liệu deploy EC2/GCP: cấu hình môi trường và vận hành. Không sửa .env thật hoặc thêm secret vào source.
- observability/ObservabilityMongoStore dùng Mongo driver với pool riêng, writer/service và dto cho rate_limit_events và redis_server_logs; controller observability và cấu hình retention/index riêng.
- deploy/observability/: Dockerfile và cấu hình Fluentd collector, plugin MongoDB, parser, buffer và ví dụ biến môi trường an toàn.
- compose.yaml: thêm collector, logging driver của Redis, giới hạn tài nguyên và local log cache. Kiểm chứng mức sử dụng RAM trên VM hiện tại trước khi bật.

Frontend:

- src/common/types/http.type.ts: thêm metadata thời gian chờ.
- src/common/services/axios.ts: đọc Retry-After và sửa cách giữ phiên khi gặp lỗi tạm thời.
- Chỉ các trang/hook gọi API được chọn: xử lý 429 và backoff polling nếu có.
- src/features/observability/: API client, kiểu dữ liệu, bộ lọc và hai tab Giới hạn API / Log Redis.
- Router và menu Developer tools: thêm trang quản trị có guard ADMIN; tái sử dụng các thành phần bảng hiện có.

## 10. Thứ tự thực hiện và tiêu chí hoàn thành

- [x] Bước 1: Chốt toàn bộ 78 method / 85 URL lấy danh sách hiện có, bao gồm server proxy IoT/AI; ghi manifest và danh mục đầy đủ.
- [x] Bước 2: Thêm Spring Data Redis, cấu hình Redis nội bộ/ngoài, Compose local/deploy, timeout, namespace và feature flag.
- [x] Bước 3: Viết Lua sliding window và service; đã chạy test Redis thật với hai client độc lập, 100 request đồng thời, TTL và ranh giới cửa sổ.
- [x] Bước 4: Tích hợp principal giữ nguyên username, annotation, interceptor, response 429/503, Retry-After và CORS.
- [x] Bước 5: Gắn annotation vào 78 method; test metadata đối chiếu đầy đủ alias và loại các API ghi trả List.
- [x] Bước 6: HTTP client đọc Retry-After/Request ID, giữ phiên khi lỗi tạm thời; UI giám sát giữ dữ liệu và polling có backoff. Không tự retry tất cả POST; không sửa mobile trong phạm vi web/server này.
- [x] Bước 7: Tạo nguồn sự kiện rate limit, collector Redis, collection MongoDB và API đọc log được phân quyền.
- [x] Bước 8: Xây UI hai tab, bộ lọc, phân trang và cập nhật định kỳ có kiểm soát.
- [x] Bước 9: Chạy kiểm thử, cập nhật hướng dẫn deploy và bàn giao diff để review.

Kết quả kiểm chứng ngày 29/10/2026 (cập nhật sau triển khai đầy đủ):

- [x] 29 test backend liên quan qua (0 failure/error/skip), gồm 10 HTTP/Security, 6 writer/query/status, 2 Mongo/pipeline, 6 inventory/Lua/dependency và 5 API contract/auth/file async. Backend compile; Lua trên Redis thật với hai client độc lập, 100 request đồng thời, chỉ 5 lượt được chấp nhận; TTL/rìa cửa sổ và lỗi dependency.
- [x] Writer queue/batch, tổng hợp, trạng thái Redis, redaction và lỗi MongoDB ngoài request path; kiểm thử MongoDB test thật về TTL index/BSON Date, lọc môi trường và retention.
- [x] Redis stdout đi qua Docker fluentd driver → collector → MongoDB test; collector chạy nonroot uid 999, filesystem read-only và named volume buffer ghi được, không mount Docker socket. Dừng collector rồi restart Redis vẫn trả PONG; collector phục hồi được.
- [x] HTTP/Security: ADMIN được đọc, EMPLOYEE dù có quyền audit vẫn bị từ chối; diagnostic API không gọi Redis limiter; validation query và thời gian.
- [x] Snapshot hợp đồng API giữ các route cũ, chỉ thêm annotation và 3 route/DTO giám sát; auth lifetime và file async regression.
- [x] Frontend format/lint/build và 26 test qua; kiểm thử helper HTTP/Retry-After, polling, quyền menu; kiểm tra trình duyệt bằng API fixture, desktop/mobile, HTML là text và giữ dữ liệu/phiên khi 503.
- [x] Compose kiểm tra bằng env example an toàn; tài liệu .env và deploy theo mô hình GCE VM + Docker Compose tại [OBSERVABILITY.md](OBSERVABILITY.md).
- [x] Tích hợp deploy ngày 30/10/2026: stack chung deploy/compose.stack.yml đã thêm Redis/collector trên sdms-internal; pipeline build collector và đợi Redis healthy/PONG trước khi recreate backend. Cần đưa cả thay đổi backend và cấu hình stack repo IoT lên main rồi chạy pipeline; chưa xác minh trên VM thật.
- [ ] Deploy và đo tài nguyên/latency trên VM Google Cloud thật: chưa thực hiện; cần môi trường/credentials deploy. Các giới hạn RAM/buffer trong Compose chưa thay thế số đo tải production.
- [ ] Test ứng dụng mở rộng chưa hoàn toàn qua: SmartDormitoryManagementSystemServerApplicationTests gặp lỗi fixture H2 trùng username admin trong RelationshipApiTestSupport.committedFixtures. Chạy riêng lớp này được 1/3 test qua, 2 lỗi dựng fixture; không sửa fixture/DB nghiệp vụ trong đợt này. Không coi toàn bộ test suite là đã qua.

Các bước triển khai mã nguồn và bàn giao của phạm vi này đã hoàn thành; deploy thật và lỗi fixture H2 có sẵn được theo dõi riêng.

Các ca kiểm thử bắt buộc:

- 5 request liên tiếp được qua; request thứ 6 trong cửa sổ nhận 429.
- Request được qua lại sau khi timestamp tương ứng rời cửa sổ; không có burst do reset theo mốc thời gian cố định.
- 100 request cùng key phát trong cùng cửa sổ, qua hai client/instance độc lập, chỉ tối đa 5 request được chấp nhận.
- Hai user, hai HTTP method hoặc hai key API khác nhau có bộ đếm riêng.
- Alias cùng API, các bộ lọc, body ID và số trang khác nhau vẫn dùng chung bộ đếm tương ứng.
- Nhiều request có cùng timestamp vẫn được đếm riêng.
- TTL dọn key; request bị từ chối không kéo dài thời gian sống của key.
- Retry-After và response JSON đúng; trình duyệt đọc được header qua CORS.
- API không có annotation và các API ghi không bị bộ giới hạn này tác động.
- Xác thực/phân quyền hiện tại tiếp tục hoạt động; request không hợp lệ không được gọi Controller.
- Async redispatch không tiêu thụ lượt lần hai.
- Redis lỗi trả 503 trong thời gian timeout cho phép; feature flag tắt thì không gọi bộ giới hạn và không gây health lỗi do Redis.
- Frontend giữ dữ liệu và phiên khi nhận 429/503, polling chờ đúng thời gian.
- Chỉ ADMIN truy cập được API và UI log; gọi trực tiếp API bằng tài khoản khác vẫn bị từ chối.
- Phân trang/lọc log ở backend, retention và hiển thị timezone đúng; message chứa HTML/script chỉ được hiển thị như text.
- Redis startup/shutdown log đi qua collector và xuất hiện ở tab Redis; sự kiện BLOCKED/Redis lỗi xuất hiện ở tab Giới hạn API.
- Collector dừng/mất kết nối, MongoDB lỗi hoặc buffer đầy không làm Redis/nghiệp vụ bị chặn do đường ghi log; UI hiển thị trạng thái chưa cập nhật phù hợp.
- Khi Redis down vẫn đọc được lịch sử MongoDB; không có vòng phụ thuộc bộ giới hạn Redis làm mất khả năng xem log sự cố.
- Polling UI không chạy khi tab bị ẩn, không chồng request và có backoff; đánh giá CPU/RAM/dung lượng log trong kiểm thử triển khai.

Chỉ chạy Redis test và database test riêng. Không chạy test tích hợp với .env hoặc database thật. Biên dịch bằng .\mvnw.cmd -DskipTests compile; chọn các test phù hợp và sử dụng cấu hình test tách biệt theo PROJECT_RULES.md.

## 11. Tài liệu tham chiếu

- [Redis rate limiter](https://redis.io/docs/latest/develop/use-cases/rate-limiter/): Sorted Set, bộ đếm chung và Lua nguyên tử.
- [Spring Data Redis scripting](https://docs.spring.io/spring-data/redis/reference/redis/scripting.html): thực thi và cache Lua script qua RedisTemplate.
- [Spring HandlerInterceptor](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/servlet/HandlerInterceptor.html): thời điểm preHandle và lifecycle async.
- [HTTP Retry-After](https://www.rfc-editor.org/rfc/rfc9110.html#section-10.2.3): thời gian chờ tính theo giây.
- [Redis security](https://redis.io/docs/latest/operate/oss_and_stack/management/security/): giới hạn truy cập Redis trong mạng tin cậy.
- [Docker Compose logs](https://docs.docker.com/reference/cli/docker/compose/logs/): xem log các service trong Compose.
- [Redis SLOWLOG](https://redis.io/docs/latest/commands/slowlog/): command vượt ngưỡng thực thi.
- [Redis MONITOR](https://redis.io/docs/latest/commands/monitor/): xem command trực tiếp khi chẩn đoán.
- [Docker Fluentd logging driver](https://docs.docker.com/engine/logging/drivers/fluentd/): gửi log container tới collector, hỗ trợ kết nối bất đồng bộ.
- [Docker dual logging](https://docs.docker.com/engine/logging/dual-logging/): giữ log cache local khi dùng logging driver ngoài.
- [Fluentd MongoDB output plugin](https://docs.fluentd.org/output/mongo_replset.html): ghi log bất đồng bộ theo batch vào MongoDB; cần cài plugin trong image collector.
- [MongoDB TTL indexes](https://www.mongodb.com/docs/current/core/index-ttl/): retention cho collection log, xóa theo tác vụ nền.
