# Nhân viên, import CSVC, xóa phòng và AI đọc dữ liệu

Cập nhật 31/10/2026. API có prefix `/api/sdms/v1`, dùng JWT hiện tại. Các API đọc mới đều dùng POST. Dữ liệu mẫu dưới đây dành cho DB kiểm thử.

## Chuẩn bị database

1. Sao lưu PostgreSQL và kiểm tra phục hồi trên DB bản sao. Dừng các tác vụ ghi trong cửa sổ triển khai.
2. Chạy `employee_management_schema.sql` và `facility_import_constraints.sql` với `psql -v ON_ERROR_STOP=1 -f <file>`. Script nhân viên tạo sequence cấp mã NV; `ddl-auto=update` không thay thế bước này.
3. Khởi động BE → AI service → web/mobile; kiểm tra tài khoản và dữ liệu theo checklist của kế hoạch ở thư mục cha.

Các script chưa được chạy trên DB thật trong lần sửa mã nguồn này. Giá phòng giữ nguyên cách cũ (giá từng phòng, giá cơ bản theo tòa); bản cập nhật này không thay đổi giá.

## Xóa phòng

`POST /management/rooms/deletability {id}` trả `{roomId,deletable,code,usages:[{code,label,count}]}`. Cần quyền quản lý CSVC. `POST /management/rooms/delete {id}` trả 204 khi xóa được; 409 `ROOM_IN_USE` có `details` nếu đã phát sinh.

`POST /management/rooms/delete-batch {ids:[...]}` (≤100) trả `{deleted:[id],blocked:[<deletability>]}`; phòng không tồn tại trả `ROOM_NOT_FOUND` trong blocked. Giường còn người/giữ chỗ/bảo trì và mọi entity JPA tham chiếu Room/Bed được kiểm tra. Thiết bị IoT được gỡ gán; sự cố và lịch sử nghiệp vụ giữ nguyên. Phòng bị chặn có thể chuyển sang MAINTENANCE để ngừng tiếp nhận.

## Nhân viên

Chỉ ADMIN dùng `/management/employees/*`.

- `/search`: page/size, keyword, status, role, position, buildingId. Loại hồ sơ xóa mềm.
- `/statistics`, `/detail {id}`: hồ sơ, quyền hiện có, tòa phụ trách, lastLoginAt.
- `/create`: username, fullName, email?, phone?, gender?, birthDate?, address?, position, department?, hiredDate?, role ADMIN/EMPLOYEE, password?, buildingIds[]. Username/mã NV duy nhất; email/phone được kiểm tra toàn bộ users.
- `/update {id,data}`: cùng hồ sơ; không đổi username và không đổi mật khẩu qua form này.
- `/status {id,status,reason}`: ACTIVE/ON_LEAVE/INACTIVE. INACTIVE khóa tài khoản, thu hồi refresh token.
- `/reset-password {id}`: mật khẩu tạm mới, thu hồi refresh token.
- `/delete {id}`: xóa mềm, khóa tài khoản. Chặn tự xóa/tự khóa và làm mất admin hoạt động cuối cùng.

Tạo/reset trả `{employee,temporaryPassword}`. Mật khẩu tự sinh chỉ hiện một lần cho admin bàn giao riêng; không gửi email chứa mật khẩu. Audit không lưu mật khẩu/token. JWT cũ bị từ chối khi tài khoản inactive/đã xóa; reset mật khẩu thu hồi refresh token, access token còn hạn tuân theo cơ chế JWT hiện tại.

## Import

`POST /management/{assets|rooms|employees}/import-template` trả Excel với sheet Dữ liệu/Hướng dẫn/Danh mục. FE đọc `.xlsx` hoặc `.csv` UTF-8, BOM, dấu phẩy/chấm phẩy, ô có dấu nháy/xuống dòng, giới hạn 10 MB/1000 dòng.

`POST /management/{kind}/import`:

```json
{"mode":"CREATE_ONLY","dryRun":true,"rows":[{"rowNumber":2,"code":"TS-DEMO","name":"Quạt","type":"Điện","condition":"Tốt"}]}
```

Kết quả: `{total,created,updated,skipped,dryRun,errors:[{rowNumber,code,field,reason}],credentials:[]}`. Nhân viên dùng username làm khóa; phòng dùng mã phòng làm khóa và nhận `type` (tên loại, tùy chọn), `capacity`, `hasBunkBeds` (Có/Không), `price`. Danh mục vị trí chấp nhận ID/tên/mã, kiểm tra nhất quán tòa/tầng/phòng và từ chối tên mơ hồ. Ngày dùng ISO hoặc dd/MM/yyyy.

CREATE_ONLY từ chối mã có sẵn. UPSERT thay hồ sơ: ô trống xóa trường tùy chọn và phân công tòa; riêng status/condition/role trống giữ nguyên. Password chỉ dùng cho tạo mới. Dry run kiểm dữ liệu nhưng không ghi; khi nhập thật, mỗi dòng có transaction riêng để một lỗi không rollback dòng khác. Phải kiểm lại ở BE khi lưu vì dữ liệu có thể thay đổi sau preview. Room import sinh giường theo sức chứa; giảm sức chứa chỉ xóa giường không còn người/giữ chỗ/lịch sử.

`POST /management/imports/errors/export {errors:[...]}` trả Excel lỗi. Quyền assets=`tai_san.quan_ly`, rooms=`co_so_vat_chat.quan_ly`, employees=ADMIN. Giới hạn 1000 dòng cũng được kiểm tại API.

## AI đọc dữ liệu

30 tool: 15 tool cũ + 13 tool nghiệp vụ mới + `quy_dinh_hien_hanh` + `tra_cuu_du_lieu`. Không cấp SQL tùy ý. Spring kiểm JWT, quyền, nguồn dữ liệu và scope trước mỗi lượt; tool chạy read-only. Sinh viên chỉ đọc hồ sơ/dữ liệu phòng hiện tại của mình hoặc dữ liệu công khai. Nhân viên không có quyền đọc hồ sơ nhân sự của ADMIN.

Các nguồn mới: facility_data, staff_data, structured_query, policy_data. Nguồn cha personal_data/management_data vẫn được kiểm. Tắt nguồn ở cấu hình cũng chặn entity tương ứng trong structured query.

Structured query nhận entity, filters(field/op/value), aggregation(list/count/sum/avg/min/max), field, groupBy, sortBy, sortDir, limit≤50. Danh sách entity/field được dựng theo quyền trong mô tả tool. Giá trị in/between truyền dưới dạng chuỗi JSON của mảng. Tổng/gộp tính toàn bộ tập phù hợp trước giới hạn hiển thị, timeout 3 giây. Không trả CCCD, mật khẩu, token, tài khoản; email/SĐT bị che ở biên gửi cho model và UI.

Quy định linh động: tool `quy_dinh_hien_hanh` (mọi vai trò, nguồn `policy_data`) đọc trực tiếp cấu hình đang chạy — lịch chốt chỉ số và hạn đóng điện nước (kỳ này, kỳ sau, phiên bản lịch sắp áp dụng), ân hạn và mức xử lý khi chậm đóng, số đợt đăng ký đang mở/sắp mở kèm thời gian bắt đầu/kết thúc và kỳ lưu trú, hạn thanh toán đơn đăng ký, hạn tất toán chuyển phòng. Ban quản lý đổi cấu hình thì câu trả lời đổi theo, không cần sửa tài liệu nội quy. Bộ phân loại câu hỏi của AI service xếp các câu hỏi về mốc/thời hạn này vào nhóm DATA thay vì tra tài liệu.

AI service mặc định 4 vòng, mô tả tool tối đa 16000 ký tự, cắt danh sách giữ tổng/chứng cứ. Bộ 32 fixture tiếng Việt kiểm tra bằng model giả lập; không phải số đo độ chính xác Gemini thật. Xem `smart-dormitory-management-system-ai/docs/chat-database-evaluation.md` ở repo AI.

## Kiểm tra thủ công

Import `postman/SDMS-Management-Updates.postman_collection.json`, đặt base_url/staff_token và các ID của DB thử. Các request ghi có tên riêng, chạy từng request sau khi xem body. Trang web: Cài đặt → Quản lý nhân viên; Import ở Tài sản/Phòng/Nhân viên. Trợ giúp đã có hai hướng dẫn vi/en.
