# Swagger UI của server

Chạy server ở cổng 8080 rồi mở:

- Swagger UI: `http://localhost:8080/api/sdms/v1/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/api/sdms/v1/v3/api-docs`

Để thử API cần đăng nhập, gọi `POST /auth/login`, sao chép `accessToken` trong phản hồi, chọn **Authorize** ở góc trên Swagger UI và dán token. Swagger tự thêm tiền tố `Bearer` vào header.

Swagger được bật mặc định khi chạy local. Với profile `prod`, đặt `SWAGGER_ENABLED=true` nếu muốn mở tài liệu API; mặc định profile này tắt Swagger.
