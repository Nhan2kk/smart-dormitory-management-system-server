# Tinh gọn quan hệ entity — trạng thái schema sạch

Nhánh `refactor/simplify-entity-relations`. Code giữ 53 entity, bỏ 24 association dư và thêm 4 vai trò người xử lý: 113 association sở hữu + 2 kế thừa = 115 quan hệ. Danh mục code biên dịch khớp target; 10 mappedBy hợp lệ.

Theo yêu cầu reset mới nhất, đã bỏ **12 cột legacy** khỏi code/schema mới, không còn duy trì các cột/FK trùng để rollback. Snapshot tòa/tầng vẫn giữ và có 12 FK bảo vệ lịch sử; phòng đi qua giường hoặc hóa đơn, sinh viên biên bản đi qua đăng ký gốc. Bốn quan hệ người xử lý hỗ trợ Employee/Admin qua User, giữ username snapshot trong JSON API.

Bộ seed được chọn: `seed.sql`, `seed_facilities.sql`, `seed_relationship_defaults.sql`. Đã kiểm chứng reset localhost, có backup và transaction rollback khi lỗi, nạp đúng 210 sinh viên/420 liên hệ/30 phòng/30 thiết bị IoT/2 nhân viên. Build và 29 test PostgreSQL gần nhất đều qua, gồm API, startup migration, schema, dữ liệu seed và trạng thái lưu trú; trước đó 24 test H2 đã qua.

Sau lần kiểm chứng trên, người dùng yêu cầu xóa toàn bộ file kiểm thử backend. Đã gỡ `src/test`, tài nguyên kiểm thử và dependency/cấu hình Maven chỉ dùng cho test. Các số liệu kiểm thử trong tài liệu là kết quả trước khi xóa; bộ test không còn trong bản code hiện tại. Code nghiệp vụ và database không thay đổi trong lần dọn này.

**Đã reset Supabase nguồn ngày 03/11/2026 theo yêu cầu người dùng, sau backup. Hibernate validate/audit/seed login đều qua.** Startup guard không tự xóa bảng; nó dừng nếu còn cột legacy. Reset nguồn đã hoàn tất: 68 bảng, 142 FK, 210 sinh viên/420 liên hệ/30 phòng/30 thiết bị IoT/2 nhân viên/0 đăng ký. Workspace .env dùng validate/never; người dùng tự chạy BE. MongoDB/Redis không nằm trong phạm vi reset.

- [Quy trình reset, lệnh chạy và seed](POSTGRES_CLEAN_RESET.md)
- [Plan đầy đủ và các quyết định](ENTITY_RELATIONSHIP_SIMPLIFICATION_PLAN.md)
- [Danh mục quan hệ](ENTITY_RELATIONSHIP_SIMPLIFICATION_MANIFEST.json)
- [Chi tiết người xử lý](REQUEST_PROCESSOR_RELATIONSHIPS.md)
- [Mốc trước khi bỏ cột legacy](history/ENTITY_RELATIONSHIP_SIMPLIFICATION_BEFORE_CLEAN_RESET.md)

Rollback sau reset cần backup và code/schema tương thích; không chỉ chuyển về artifact cũ vì các cột legacy đã bị bỏ.

Đã khôi phục đủ 30 thiết bị từ backup sau khi phát hiện chúng không có trong seed SQL ban đầu; đã bổ sung seed và kiểm thử giữ cấu hình thiết bị qua các lần khởi động BE.

Theo yêu cầu tiếp theo, đã đưa toàn bộ 210 sinh viên trên Supabase về chưa lưu trú (`not_registered`) sau backup: không còn vị trí/ngày lưu trú hoặc giường được gán/giữ chỗ. Giữ nguyên tài khoản, liên hệ, thiết bị và trạng thái bảo trì. Seed mặc định cũng bắt đầu ở trạng thái này; resolver và bộ lọc được kiểm chứng chỉ đọc trên nguồn.
