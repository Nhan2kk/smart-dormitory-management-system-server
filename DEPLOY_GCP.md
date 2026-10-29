# Deploy backend lên Google Cloud Compute Engine bằng Docker

> Redis rate limit đã được thêm vào Compose cho các API lấy danh sách tại server, kể cả proxy IoT/AI. Xem [danh mục API và cấu hình Redis](docs/READ_RATE_LIMITED_APIS.md). Redis ở mạng nội bộ, không mở cổng 6379 trên VM; nếu Redis lỗi thì các API trong danh mục trả 503.

Compose triển khai **Spring Boot server + Redis + collector log**. Frontend và PostgreSQL không chạy
trong Docker Compose này. Backend kết nối tới PostgreSQL bên ngoài như Cloud SQL,
Aiven hoặc một PostgreSQL server khác.

Cấu hình khớp với VM trong ảnh:

- Instance: `sdms-server`
- Zone: `asia-southeast1-a`
- OS: Ubuntu Minimal 24.04 LTS, x86_64
- API port: `8080`
- Base path: `/api/sdms/v1`

## 1. Chuẩn bị Google Cloud VM

Trong **Compute Engine > VM instances > sdms-server**:

1. Đổi External IP sang **Static** để địa chỉ không đổi khi VM bị dừng.
2. Tạo firewall rule chỉ cho phép TCP `8080` nếu cần gọi API trực tiếp để demo.
3. Giới hạn SSH theo IP quản trị hoặc dùng IAP khi có thể.
4. Không mở cổng PostgreSQL `5432` trên VM này vì database nằm bên ngoài.

Khuyến nghị cho demo: tối thiểu 2 vCPU, 2–4 GB RAM và 20 GB disk. Production nên đặt
Nginx hoặc HTTPS Load Balancer ở trước backend, public cổng `443` và đóng `8080`.

Nhấn nút **SSH** trên trang instance để mở terminal trong trình duyệt.

## 2. Cài Docker Engine và Docker Compose

Chạy trên VM Ubuntu:

```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl git openssl
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg \
  -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc

echo "Types: deb
URIs: https://download.docker.com/linux/ubuntu
Suites: $(. /etc/os-release && echo \"${UBUNTU_CODENAME:-$VERSION_CODENAME}\")
Components: stable
Architectures: $(dpkg --print-architecture)
Signed-By: /etc/apt/keyrings/docker.asc" \
  | sudo tee /etc/apt/sources.list.d/docker.sources >/dev/null

sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io \
  docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
sudo usermod -aG docker "$USER"
```

Đăng xuất rồi SSH lại để quyền nhóm `docker` có hiệu lực:

```bash
exit
```

Sau khi kết nối lại:

```bash
docker version
docker compose version
```

## 3. Lấy source server

```bash
git clone BACKEND_REPOSITORY_URL smart-dormitory-management-system-server
cd smart-dormitory-management-system-server
```

Với repository private, dùng GitHub Deploy Key hoặc token chỉ có quyền đọc. Không ghi
token vào source code hay file môi trường.

## 4. Chuẩn bị PostgreSQL bên ngoài

Tạo database và user riêng cho ứng dụng. Nếu dịch vụ database có IP allowlist, thêm
Static External IP của VM `sdms-server`.

Chuỗi JDBC mẫu:

```text
jdbc:postgresql://DATABASE_HOST:5432/smart_dormitory_management_system?sslmode=require
```

Cloud SQL nên kết nối qua Cloud SQL Auth Proxy hoặc private IP thay vì public database
IP. Với Aiven hoặc nhà cung cấp khác, giữ `sslmode=require` và làm theo cấu hình TLS
của nhà cung cấp.

## 5. Khai báo biến môi trường

```bash
cp .env.production.example .env.production
chmod 600 .env.production
openssl rand -base64 48
nano .env.production
```

Điền giá trị thật:

```dotenv
DB_URL=jdbc:postgresql://DATABASE_HOST:5432/smart_dormitory_management_system?sslmode=require
DB_USERNAME=DATABASE_USER
DB_PASSWORD=DATABASE_PASSWORD

JWT_SECRET=base64:OUTPUT_CUA_OPENSSL
CORS_ALLOWED_ORIGINS=https://your-frontend-domain.example

JPA_DDL_AUTO=update
SQL_INIT_MODE=always

DB_POOL_MAX_SIZE=10
DB_POOL_MIN_IDLE=2
DB_CONNECTION_TIMEOUT_MS=30000
```

Nếu frontend chưa có domain, có thể tạm dùng origin đang chạy frontend, ví dụ
`http://FRONTEND_IP:5173`. Không dùng `*` cho production và không commit
`.env.production`.

## 6. Build và chạy server

```bash
docker compose config --quiet
docker compose up -d --build
docker compose ps
docker compose logs --tail=200 backend
```

Dockerfile dùng multi-stage build: Maven/Java 21 chỉ tồn tại ở build stage; runtime
chạy bằng JRE 21 với user không phải root. Container có healthcheck và tự khởi động lại
sau khi Docker/VM restart.

Kiểm tra trên VM:

```bash
curl http://localhost:8080/api/sdms/v1/actuator/health
```

Kết quả mong đợi:

```json
{"status":"UP"}
```

Nếu đang mở firewall TCP `8080`, kiểm tra từ máy cá nhân:

```bash
curl http://EXTERNAL_IP:8080/api/sdms/v1/actuator/health
```

API base URL cho frontend khi demo trực tiếp:

```text
http://EXTERNAL_IP:8080/api/sdms/v1
```

Nếu healthcheck lỗi, xem nguyên nhân bằng:

```bash
docker compose ps
docker compose logs --tail=300 backend
docker inspect --format='{{json .State.Health}}' sdms-backend
```

## 7. Khóa chế độ khởi tạo database

Lần đầu backend dùng `update/always` để tạo schema và nạp seed. Sau khi ứng dụng chạy
thành công, sửa `.env.production`:

```dotenv
JPA_DDL_AUTO=validate
SQL_INIT_MODE=never
```

Tạo lại container để áp dụng:

```bash
docker compose up -d --force-recreate backend
docker compose ps
```

## 8. Domain và HTTPS

Không nên để frontend HTTPS gọi backend HTTP vì trình duyệt sẽ chặn mixed content.
Cho production:

1. Trỏ domain API, ví dụ `api.example.com`, về Static External IP hoặc HTTPS Load
   Balancer.
2. Cấp chứng chỉ TLS bằng Google-managed certificate hoặc Nginx/Certbot.
3. Chỉ public TCP `443`; đóng firewall TCP `8080` từ Internet.
4. Reverse proxy `https://api.example.com` tới `http://127.0.0.1:8080`.
5. Đặt `CORS_ALLOWED_ORIGINS` đúng domain frontend rồi recreate backend.

## 9. Cập nhật phiên bản

```bash
cd ~/smart-dormitory-management-system-server
git pull --ff-only
docker compose up -d --build
docker compose ps
docker compose logs --tail=200 backend
```

## 10. Lệnh vận hành

```bash
# Theo dõi log
docker compose logs -f --tail=200 backend

# Restart
docker compose restart backend

# Dừng server
docker compose down

# Xem tài nguyên đang dùng
docker stats sdms-backend
```

`docker compose down` xóa container/network backend, Redis và collector, không ảnh hưởng database
bên ngoài.

## Redis và UI xem log

Cấu hình hiện tại phù hợp VM chạy Docker Compose: `REDIS_HOST=redis`, port 6379, `REDIS_USERNAME=` và `REDIS_PASSWORD=` để trống vì Redis chưa bật ACL/AUTH và không publish cổng ra ngoài. Không điền mật khẩu ngẫu nhiên ở backend nếu chưa cấu hình tương ứng tại Redis. Namespace production là `sdms:prod:read-rate-limit:v1:`; TLS Redis=false chỉ áp dụng mạng Compose nội bộ này.

Đã có collector và UI ADMIN **Developer tools → Giám sát Redis & API** (`/settings/observability`): sự kiện 429/Redis lỗi và stdout Redis được lưu vào MongoDB, mặc định 7 ngày. Cần deploy cả frontend mới. Thêm các biến `OBSERVABILITY_*` từ `.env.production.example`, giữ nguyên secret thật; backend và collector dùng chung `MONGODB_URI` hiện có (phải chứa database). Không mở các cổng 6379/24224/24220 trên firewall. Collector dùng thêm giới hạn RAM 256 MiB, cần theo dõi tài nguyên trên VM.

```bash
docker compose config --quiet
docker compose up -d --build
docker compose exec -T redis redis-cli ping
docker compose logs --tail=100 redis redis-log-collector
```

Xem cấu hình đầy đủ, quyền MongoDB, local/test và xử lý sự cố tại [docs/OBSERVABILITY.md](docs/OBSERVABILITY.md). Đổi env_file cần recreate container để nạp biến mới. Việc restart Redis có thể reset quota ngắn hạn.

## 11. Checklist production

- Static External IP hoặc Load Balancer đã được cấu hình.
- Chỉ public HTTPS `443`; không public `8080` lâu dài.
- SSH được giới hạn theo IP hoặc dùng IAP.
- Secret đủ mạnh và `.env.production` có quyền `600`.
- `CORS_ALLOWED_ORIGINS` đúng domain frontend.
- Database bật TLS, IP allowlist, backup và cảnh báo dung lượng.
- Sau lần khởi tạo đã chuyển sang `validate/never`.
- Có Cloud Monitoring/Logging hoặc cơ chế thu thập log phù hợp.

## 12. Tài liệu chính thức

- Docker Engine trên Ubuntu: <https://docs.docker.com/engine/install/ubuntu/>
- Docker Compose plugin: <https://docs.docker.com/compose/install/linux/>
- SSH trong trình duyệt: <https://cloud.google.com/compute/docs/connect/ssh-in-browser>
- Static External IP: <https://cloud.google.com/vpc/docs/reserve-static-external-ip-address>
- Google Cloud firewall: <https://cloud.google.com/firewall/docs/firewalls>
