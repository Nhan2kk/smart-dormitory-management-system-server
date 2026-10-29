# Deploy backend lên Amazon EC2 bằng Docker

> Redis rate limit đã được thêm vào Compose cho các API lấy danh sách tại server, kể cả proxy IoT/AI. Xem [danh mục API và cấu hình Redis](docs/READ_RATE_LIMITED_APIS.md). Redis ở mạng nội bộ, không mở cổng 6379 trên EC2; nếu Redis lỗi thì các API trong danh mục trả 503.

Tài liệu này dùng Amazon Linux 2023, Docker Compose và PostgreSQL bên ngoài
(Aiven/RDS). Backend chạy ở cổng `8080` với context path `/api/sdms/v1`.

## 1. Tạo EC2

Cấu hình phù hợp cho môi trường demo:

- AMI: Amazon Linux 2023 mới nhất.
- Instance type: `t3.small` hoặc lớn hơn.
- Storage: tối thiểu 16–20 GB gp3.
- Gán public IPv4 hoặc Elastic IP nếu cần địa chỉ ổn định.

Security Group:

| Port | Source | Mục đích |
| --- | --- | --- |
| 22 | `YOUR_PUBLIC_IP/32` | SSH, không mở cho toàn Internet |
| 8080 | `0.0.0.0/0` | Chỉ dùng khi chạy API trực tiếp để demo |
| 80, 443 | `0.0.0.0/0` | Dùng khi đặt Nginx/ALB và HTTPS phía trước |

Production nên chỉ công khai `443`, đóng `8080`, và để reverse proxy/ALB gọi
backend qua mạng riêng.

## 2. SSH và cài Docker

```bash
chmod 400 sdms-ec2.pem
ssh -i sdms-ec2.pem ec2-user@EC2_PUBLIC_IP

sudo yum update -y
sudo yum install -y docker git
sudo service docker start
sudo systemctl enable docker
sudo usermod -a -G docker ec2-user
```

Đăng xuất rồi SSH lại để quyền nhóm `docker` có hiệu lực:

```bash
exit
ssh -i sdms-ec2.pem ec2-user@EC2_PUBLIC_IP
docker info
```

Cài Docker Compose plugin và kiểm tra:

```bash
sudo yum install -y docker-compose-plugin
docker compose version
```

Nếu package Compose không có trong repository của máy, cài plugin theo hướng
dẫn chính thức: <https://docs.docker.com/compose/install/linux/>.

## 3. Lấy source backend

```bash
git clone YOUR_GIT_REPOSITORY_URL
cd smart-dormitory-management-system/smart-dormitory-management-system-server
```

Nếu repository private, dùng deploy key hoặc GitHub token có quyền đọc tối thiểu;
không ghi token vào source code.

## 4. Khai báo biến môi trường

```bash
cp .env.production.example .env.production
chmod 600 .env.production
openssl rand -base64 48
nano .env.production
```

Điền các giá trị:

```dotenv
DB_URL=jdbc:postgresql://HOST:PORT/DATABASE?sslmode=require
DB_USERNAME=DATABASE_USER
DB_PASSWORD=DATABASE_PASSWORD
JWT_SECRET=base64:OUTPUT_CUA_OPENSSL
CORS_ALLOWED_ORIGINS=https://frontend.example.com
```

Nếu dùng Aiven và có IP allowlist, cho phép public IP/Elastic IP của EC2. Không
mở cổng PostgreSQL trên Security Group EC2 vì database không chạy trên instance
này.

### Khởi tạo database lần đầu

Để Hibernate tạo schema và nạp dữ liệu demo:

```dotenv
JPA_DDL_AUTO=update
SQL_INIT_MODE=always
```

Sau khi khởi tạo thành công, chuyển sang chế độ an toàn rồi restart:

```dotenv
JPA_DDL_AUTO=validate
SQL_INIT_MODE=never
```

Không commit `.env.production` lên Git.

## 5. Build và chạy container

```bash
docker compose config --quiet
docker compose up -d --build
docker compose ps
docker compose logs -f --tail=200 backend
```

Khi log báo ứng dụng đã khởi động, kiểm tra health:

```bash
curl http://localhost:8080/api/sdms/v1/actuator/health
```

Kết quả mong đợi:

```json
{"status":"UP"}
```

Kiểm tra từ máy cá nhân nếu đang mở cổng 8080:

```bash
curl http://EC2_PUBLIC_IP:8080/api/sdms/v1/actuator/health
```

Base URL frontend khi chạy trực tiếp:

```text
http://EC2_PUBLIC_IP:8080/api/sdms/v1
```

Nếu frontend dùng HTTPS thì backend cũng phải được phục vụ qua HTTPS để tránh
trình duyệt chặn mixed content.

## 6. Cập nhật phiên bản mới

```bash
git pull
docker compose up -d --build
docker compose ps
docker compose logs --tail=200 backend
```

Container có `restart: unless-stopped`; Docker được enable bằng systemd nên ứng
dụng tự chạy lại sau khi EC2 reboot.

## 7. Lệnh vận hành

```bash
# Xem trạng thái
docker compose ps

# Theo dõi log
docker compose logs -f --tail=200 backend

# Restart
docker compose restart backend

# Dừng
docker compose down

# Xem kết quả healthcheck chi tiết
docker inspect --format='{{json .State.Health}}' sdms-backend
```

## 8. Checklist production

- Dùng domain và HTTPS qua ALB hoặc Nginx; không công khai cổng 8080.
- Giới hạn SSH port 22 theo IP quản trị.
- Đặt `CORS_ALLOWED_ORIGINS` đúng domain frontend, không dùng `*`.
- Đặt `JPA_DDL_AUTO=validate` và `SQL_INIT_MODE=never` sau lần khởi tạo.
- Lưu secret trong AWS Systems Manager Parameter Store/Secrets Manager nếu triển
  khai theo CI/CD; file `.env.production` chỉ phù hợp giai đoạn đầu.
- Bật backup và IP allowlist cho PostgreSQL.
- Gắn CloudWatch/agent hoặc cơ chế thu thập log khi đưa vào vận hành thật.

## 9. Tài liệu chính thức

- AWS: cài Docker trên Amazon Linux 2023:
  <https://docs.aws.amazon.com/AmazonECS/latest/developerguide/create-container-image.html>
- AWS: quy tắc Security Group tham khảo:
  <https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/security-group-rules-reference.html>
- Docker: cài Docker Compose plugin trên Linux:
  <https://docs.docker.com/compose/install/linux/>
- Docker: multi-stage build:
  <https://docs.docker.com/get-started/docker-concepts/building-images/multi-stage-builds/>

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
