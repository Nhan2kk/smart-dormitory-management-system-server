# Giám sát Redis và giới hạn API

Ngày cập nhật: 29/10/2026. Đã triển khai mã nguồn và kiểm thử bằng Redis/MongoDB test riêng; chưa thực hiện deploy lên Google Cloud thật.

## Giao diện và nguồn dữ liệu

ADMIN mở **Developer tools → Giám sát Redis & API**, route frontend `/settings/observability`.

- **Giới hạn API**: các lượt `BLOCKED`, Redis mất kết nối và phục hồi. Những lượt bị chặn cùng user/method/key API/instance được tổng hợp trong từng khoảng 10 giây; `count` là số lượt, Request ID là một mẫu trong nhóm. Request được cho qua không tạo một dòng log riêng.
- **Log Redis**: stdout/stderr của container Redis, gồm khởi động, restart, cảnh báo và lỗi server. Đây không phải lịch sử tất cả command hoặc bản sao `MONITOR`/`SLOWLOG`.
- Ba trạng thái độc lập: kết nối Redis, bộ thu log và MongoDB lưu lịch sử. Redis có thể vẫn chạy khi collector mất kết nối. Không có log mới trên Redis ít hoạt động không tự chứng minh collector bị lỗi.

UI dùng phân trang tại backend (10/20/50/100/200/500 dòng), bộ lọc thời gian, từ khóa, loại sự kiện/key API hoặc mức log/instance. Tự làm mới mỗi 10 giây ở trang đầu, dừng khi tab trình duyệt bị ẩn hoặc đang xem trang lịch sử. Request không chồng nhau; khi lỗi tăng khoảng chờ và giữ dữ liệu trước đó. Lỗi được báo bằng toast một lần cho mỗi chuỗi lỗi liên tiếp. Có tiếng Việt/Anh và giao diện mobile.

Các API đều cần JWT và role ADMIN, kể cả gọi trực tiếp ngoài UI. Context path hiện tại là `/api/sdms/v1`:

| Method và route | Kết quả |
| --- | --- |
| POST `/management/observability/rate-limit-events/search` | PageResponse sự kiện rate limit |
| POST `/management/observability/redis-logs/search` | PageResponse log Redis |
| POST `/management/observability/status` | Trạng thái nguồn, thời điểm log mới nhất, queue/drop trên backend instance đang nhận request |

Body search tùy chọn: `from`, `to` (ISO UTC), `page` (từ 0), `size` (1–500), `keyword` (tối đa 100 ký tự), `apiKey`, `userId`, `eventType`, `level`, `instance`. Mặc định 24 giờ gần nhất, size 20. Backend cố định sort thời gian/ID giảm dần, khóa environment bằng cấu hình và chặn truy vấn vượt thời hạn lưu. Không nhận Mongo query tùy ý. Ba route chẩn đoán này không phụ thuộc bộ giới hạn Redis để vẫn đọc được lịch sử khi Redis hỏng; quyền ADMIN và giới hạn query luôn được kiểm tra.

## Deploy trên Google Compute Engine / VM chạy Docker Compose

Compose gồm backend, Redis và collector Fluentd; PostgreSQL/MongoDB vẫn dùng dịch vụ bên ngoài đã cấu hình. Backend gọi Redis qua tên service **`redis`**, không dùng `localhost` bên trong container.

Trong `.env.production` trên VM, thêm hoặc điều chỉnh các biến dưới đây. Giữ nguyên các secret/database hiện có:

```dotenv
READ_RATE_LIMIT_ENABLED=true
READ_RATE_LIMIT_KEY_PREFIX=sdms:prod:read-rate-limit:v1:
REDIS_HOST=redis
REDIS_PORT=6379
REDIS_USERNAME=
REDIS_PASSWORD=
REDIS_SSL_ENABLED=false
REDIS_CONNECT_TIMEOUT=300ms
REDIS_COMMAND_TIMEOUT=300ms

OBSERVABILITY_ENABLED=true
OBSERVABILITY_ENVIRONMENT=prod
OBSERVABILITY_RETENTION_DAYS=7
OBSERVABILITY_COLLECTOR_STATUS_URL=http://redis-log-collector:24220/api/plugins.json
```

**Username/password Redis để trống được với cấu hình Compose hiện tại:** Redis chưa bật ACL/AUTH, không publish 6379 và chỉ các container tin cậy cùng mạng Docker truy cập. Tự điền password phía backend không bật password phía Redis; muốn bật phải cấu hình cả Redis ACL và backend/healthcheck tương ứng. Không dùng cách bỏ password này khi Redis mở ra mạng không tin cậy hoặc dùng dịch vụ yêu cầu authentication. TLS=false chỉ cho kết nối nội bộ Compose hiện tại.

Backend và collector dùng chung `MONGODB_URI` hiện có, không cần biến URI riêng cho log. URI phải chứa tên database, ví dụ `mongodb+srv://USER:PASSWORD@CLUSTER/smart_dormitory_notifications`; đây là giá trị minh họa. Backend cần đọc/ghi hai collection log và tạo index; collector cần ghi `redis_server_logs`. Nếu dùng MongoDB Atlas, cho phép IP egress của VM. `OBSERVABILITY_ENVIRONMENT` phải giống nhau ở backend và collector; Compose dùng chung env_file.

Trong thư mục backend trên VM:

```bash
chmod 600 .env.production
docker compose config --quiet
docker compose up -d --build
docker compose ps
docker compose exec -T redis redis-cli ping
docker compose logs --tail=100 redis redis-log-collector backend
```

Kết quả Redis mong đợi là `PONG`. Lần build đầu cần mạng để lấy image/cài plugin collector. Rebuild/deploy frontend cùng thay đổi này để có menu và route mới. Đăng nhập ADMIN để kiểm tra cả hai tab; tạo 6 lần gọi nhanh cùng API danh sách bằng cùng user để thấy 429 và nhóm BLOCKED. Log Redis xuất hiện từ lúc pipeline được bật, không tự nhập toàn bộ log cũ.

Không mở firewall Google Cloud hoặc publish Docker cho **6379**, **24224**, **24220**. Cổng forward 24224 chỉ bind loopback cho Docker logging driver; monitor collector chỉ dùng trong mạng Compose. Production public HTTPS 443 qua reverse proxy/load balancer theo [DEPLOY_GCP.md](../DEPLOY_GCP.md). Cổng backend 8080 hiện được Compose publish cho demo; tài liệu GCP hướng dẫn đóng truy cập Internet khi chuyển production. Các cổng nội bộ này không cần rule firewall riêng trên GCE. Xem [mạng Compose](https://docs.docker.com/compose/how-tos/networking/) và [mạng/firewall Compute Engine](https://docs.cloud.google.com/compute/docs/networking/network-overview).

Khi đổi biến trong env_file, dùng `docker compose up -d --force-recreate backend redis-log-collector`; `restart` đơn thuần không nạp lại môi trường. Cần recreate Redis nếu thay cấu hình logging của container hiện có. `READ_RATE_LIMIT_ENABLED=false` tạm bỏ kiểm tra hạn mức; `OBSERVABILITY_ENABLED=false` tắt API/writer giám sát phía backend, không tự dừng service collector.

Nếu tăng lên nhiều VM, phải dùng một Redis chung hoặc backend chung mạng có cùng Redis; một Redis riêng trên mỗi VM sẽ tạo quota riêng. Nếu sau này chuyển sang Redis được quản lý, cần cấu hình endpoint/auth/TLS theo dịch vụ và thay pipeline log nguồn; collector container hiện tại chỉ thu stdout/stderr của Redis trong Compose.

## Chạy local

Backend chạy trên máy host, dùng `.env` local và URI MongoDB dành cho dev có database riêng. Không trỏ kiểm thử vào DB production.

```bash
docker compose -f compose.observability-local.yaml up -d --build
```

Giữ `REDIS_HOST=localhost`, port 6379, `READ_RATE_LIMIT_KEY_PREFIX=sdms:local:read-rate-limit:v1:`, `OBSERVABILITY_ENVIRONMENT=local` và collector URL `http://localhost:24220/api/plugins.json`. Compose local chỉ bind các cổng vào loopback. Chạy backend/frontend theo quy trình hiện có; dùng một cấu hình local này cho cả rate limit và UI log.

## Giới hạn lưu trữ và xử lý sự cố

- Redis lưu quota bằng Lua nguyên tử + TTL, tối đa 5 request được chấp nhận trong bất kỳ 2 giây nào theo userId/method/key API. Bộ giới hạn chỉ nằm ở server; danh mục [78 method / 85 URL](READ_RATE_LIMITED_APIS.md) bao gồm server proxy IoT/AI. Không thay source hai service upstream.
- Khi Redis lỗi, API trong danh mục trả 503 `READ_RATE_LIMIT_UNAVAILABLE`; API ngoài phạm vi tiếp tục theo luồng cũ. Không dùng RAM fallback làm sai quota giữa instance. Redis restart có thể reset quota ngắn hạn.
- Backend chỉ enqueue sự kiện trên request path, queue mặc định 2048, flush theo batch ngoài luồng request. MongoDB lỗi/queue đầy có thể mất log; `droppedEvents` và metric `observability.events.dropped` phản ánh số đã bỏ trên từng instance. Không retry batch không rõ kết quả để tránh đếm trùng.
- Collector có file buffer giới hạn 32 MiB, retry tối đa 1 giờ, bỏ chunk cũ khi đầy. Docker logging dùng chế độ async/non-blocking và cache local có rotation để lỗi collector không chặn Redis. Đây là lịch sử chẩn đoán có thể thiếu, không phải sổ audit nghiệp vụ bảo đảm lưu mọi sự kiện.
- `rate_limit_events` và `redis_server_logs` có `expiresAt` BSON Date + TTL index. Retention mặc định 7 ngày, cấu hình 1–30 ngày cho log mới. MongoDB xóa nền nên không biến mất tức thì; API còn lọc theo retention hiện tại. Nếu không tạo được index, storage báo DEGRADED; cần sửa quyền/index thay vì coi retention đã hoạt động.
- Message chỉ giữ trường được cho phép, giới hạn độ dài, che URI credential/token/password phổ biến; không ghi Authorization/body/query nhạy cảm. UI render nội dung như text. Độ mới dựa trên timestamp log; monitor không gửi config/URI MongoDB về trình duyệt.
- Redis 96 MiB `noeviction`, container 160 MiB; collector giới hạn 256 MiB, buffer đĩa riêng. Đây là giới hạn cấu hình, cần đo RAM/đĩa/latency trên VM thật trước khi tăng tải. Không dùng `KEYS *` hoặc bật `MONITOR` thường trực để cung cấp UI.

## Kiểm thử cô lập

`compose.observability-test.yaml` tự dựng MongoDB/Redis riêng, không đọc `.env`, không dùng DB thật. Cổng test: MongoDB 27091, Redis 16391, monitor 24292. Dữ liệu test MongoDB dùng tmpfs, bị xóa khi container dừng.

```powershell
docker compose -p sdms-observability-test -f compose.observability-test.yaml up -d --build
.\mvnw.cmd '-Dtest=ObservabilityTests,ObservabilityMongoIntegrationTests,ReadRateLimitWebTests,ReadRateLimitInventoryTests,RedisReadRateLimiterTests,RedisReadRateLimiterIntegrationTests' '-Dobservability.test.mongo.port=27091' '-Drate.limit.test.redis.port=16391' test
docker compose -p sdms-observability-test -f compose.observability-test.yaml down -v
```

Các integration test có điều kiện theo hai system properties; bỏ properties sẽ skip phần cần container. MongoDB test có ngưỡng dung lượng tạo index giảm chỉ trong file test, không áp dụng production.
