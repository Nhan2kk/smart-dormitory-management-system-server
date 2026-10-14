# Tải nhiều tệp và xuất Excel theo cột động

## Tải tệp đính kèm

`POST /attachments/batch`, authenticated ADMIN/EMPLOYEE/STUDENT. Multipart: lặp field `files` cho từng tệp. Response là mảng AttachmentResponse theo đúng thứ tự request. Endpoint đơn `/attachments` vẫn tương thích.

Giới hạn: 1–10 tệp; 10MB/tệp; 48MB nội dung/batch, request multipart 50MB. MIME hỗ trợ: JPEG, PNG, WEBP, PDF, DOCX. Endpoint batch chạy Callable ngoài luồng nhận request. Backend xác thực toàn bộ danh sách trước khi tải, chụp ID người tải trước khi chạy worker; tối đa 8 upload Cloudinary đồng thời trên một instance. Chờ tất cả worker, lưu tất cả bản ghi trong cùng transaction. Cleanup Cloudinary khi bất kỳ worker/DB flush/commit thất bại.

Web attachmentApi.uploadAll chuyển sang uploadBatch cho tất cả luồng đang sử dụng adapter. MultiFileUpload hỗ trợ kéo thả, thumbnail, dung lượng, bỏ từng tệp trước khi tải, trạng thái tải bất định (không giả lập phần trăm), giữ tệp khi upload lỗi. Đã gắn vào báo hỏng sinh viên và kiểm tra tài sản trả phòng. Mobile chọn nhiều ảnh, quality 0.7, selectionLimit tối đa 10; gửi các ảnh chưa có ID trong một batch, giữ ảnh đã tải để không tải lại.

## Tài liệu quy định

`POST /management/regulations/batch`, quyền ADMIN hoặc `noi_quy.quan_ly`. Multipart `files`, `title`, `categoryId`, `published`. Tiếp tục hỗ trợ PDF, DOCX, TXT, MD theo nghiệp vụ RAG hiện có. Response mỗi tệp: `{filename, document, error}`. Các tài liệu độc lập: thành công/lỗi riêng; tài liệu AI index lỗi lưu trạng thái FAILED để quản trị xử lý. Khi nhiều tệp, tên tệp được dùng làm tiêu đề từng tài liệu. UI giữ riêng các tệp lỗi để thử lại; không tải lại tài liệu thành công.

## API xuất chung

`POST /management/exports/excel`, authenticated ADMIN/EMPLOYEE. Đây là renderer cho dữ liệu đã lấy từ các API nghiệp vụ có phân quyền, không truy vấn entity tùy ý và không dùng tên người xuất do client gửi. Response `.xlsx`; server dựng file bằng Callable trên pool giới hạn 2–4 worker, queue 8, timeout 120 giây. Tối đa 64 cột, 50.000 dòng và 500.000 ô. Dùng SXSSFWorkbook streaming với cửa sổ 100 dòng, dọn tệp tạm sau khi xuất để giảm RAM khi báo cáo lớn.

```json
{
  "title": "BÁO CÁO / DANH SÁCH XUẤT DỮ LIỆU",
  "unit": "BAN QUẢN LÝ KÝ TÚC XÁ",
  "reportCode": "BC-001",
  "period": "10/2026",
  "columns": [
    {"key": "index", "label": "STT", "width": 8, "type": "number"},
    {"key": "studentCode", "label": "Mã / ID", "width": 24, "type": "text"},
    {"key": "amount", "label": "Số tiền", "width": 24, "type": "number"}
  ],
  "rows": [{"index": 1, "studentCode": "001234", "amount": 120000}]
}
```

Thứ tự và số cột do `columns` quyết định; bỏ qua các key khác trong dữ liệu. `text` giữ số 0 đầu và mọi nội dung bắt đầu bằng `=` là chuỗi, không phải công thức. `number` ghi ô số khi giá trị là số JSON. `date` nhận chuỗi ngày đã định dạng hiển thị. Tiêu đề navy, tên đơn vị, mã/kỳ báo cáo, bảng, thông tin xuất và chữ ký tự giãn theo số cột. Tên người xuất lấy từ tài khoản và giờ xuất theo Asia/Ho_Chi_Minh.

Web DataTable dùng các cột đang hiển thị/thứ tự ghim, loại cột thao tác, cho chọn lại các cột trước khi xuất. Nhãn và giá trị mặc định lấy từ nội dung đã định dạng của render. Có thể khai báo exportValue/exportType cho số hay dữ liệu đặc biệt. Các danh sách server đã nối nguồn toàn bộ trang theo bộ lọc: sinh viên, hồ sơ cư trú, phòng, tầng, tòa, tài sản, giường, bảo trì, trả/chuyển phòng, khoản thu, giao dịch, hóa đơn, đối soát, điện nước, đợt đăng ký, văn bản. Bảng không có nguồn lấy đủ trang ghi rõ xuất trang hiện tại; bảng client xuất toàn bộ rows đã lọc.

Các nút CSV cũ ở báo cáo và điện nước, nút xuất sinh viên/phòng/tầng/tòa/tài sản gọi chung dialog. Endpoint xuất sinh viên cũ giữ tương thích client cũ.

## Phạm vi dữ liệu hiện tại

Màn hình `/registrations/applications` đang là ComingSoonPage; luồng đăng ký chưa có trường đính kèm trong hợp đồng FE/BE. Tính năng xuất/tải ở hai vị trí này chỉ có thể nối khi nghiệp vụ tương ứng được xây dựng. Các báo cáo còn dùng mock hoặc chưa có API dữ liệu vẫn xuất dữ liệu màn hình đang có; thay thế nguồn báo cáo là nhiệm vụ riêng.

## Kiểm tra

Backend: AttachmentServiceTests, DynamicReportExcelWriterTests và StudentExcelWriterTests (hợp đồng cũ). Web: build và lint các phần thay đổi. Mobile: typecheck và lint. Kiểm thử upload dùng mock storage/repository, không gửi tệp thực lên Cloudinary.
