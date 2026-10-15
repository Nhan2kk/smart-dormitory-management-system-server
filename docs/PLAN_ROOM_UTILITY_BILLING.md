# Kế hoạch và kết quả triển khai hóa đơn điện nước phòng — task 34

Ngày: 15/10/2026. **Đã triển khai mã nguồn và hoàn tất các kiểm tra local bên dưới. Chưa deploy hoặc chạy UAT trên dữ liệu thật.**

## Nghiệp vụ

Một hóa đơn chung/phòng/kỳ, một sinh viên đang ở làm đại diện do BQL chỉ định. Chỉ đại diện được tạo QR toàn bộ tiền. Các thành viên nhận thông báo phát hành/nhắc/đã trả; quá hạn thành công nợ phòng và báo BQL. Không gán toàn bộ nợ phòng thành nợ cá nhân đại diện. Đại diện muốn chuyển/trả phòng phải bàn giao được chấp nhận. Có nợ thì BQL ghi phương án và xác nhận người tiếp tục phụ trách; người cuối phải quyết toán trước khi rời.

## 1. Khảo sát và hợp đồng — đã làm

- [x] Xác minh IoT cũ chỉ hỗ trợ tháng lịch; thêm API khoảng `(from,to]` theo timestamp cuối giờ.
- [x] Dùng toàn bộ endpoint mới là POST, DTO và quyền ADMIN/EMPLOYEE + nghiệp vụ; STUDENT + kiểm tra thành viên/đại diện ở server.
- [x] Giữ tương thích hóa đơn cá nhân, đăng ký KTX, bộ xác minh webhook và export chung hiện có.

## 2. Database và server — đã làm

- [x] Sáu entity/repository mới: account, schedule, bill, payment attempt, handover, notification outbox; thêm liên kết hóa đơn phòng trong giao dịch SePay.
- [x] Lịch chốt ngày/giờ, số ngày thanh toán/giờ hết hạn, bật tự động, thời điểm hiệu lực tương lai; ngày 29–31 dùng ngày cuối tháng khi cần.
- [x] BQL chỉ định đại diện từ người đang ở; người cũ đề nghị, người mới chấp nhận/từ chối; hủy đề nghị; lưu lịch sử thay đổi vai trò và xác nhận công nợ.
- [x] Mốc đầu kỳ một lần; xem trước/phát hành hóa đơn với snapshot thành viên, số đo nguồn/chỉ số, sản lượng và biểu giá; không thu lại khoảng đã chốt.
- [x] Khóa phòng/hóa đơn, optimistic version và unique kỳ để chống ghi đè/thu trùng.
- [x] QR toàn bộ số tiền, tái sử dụng QR còn hạn của đúng đại diện; namespace riêng không va chạm mã cũ; webhook tiền thật, giao dịch lặp/sai tiền/trả hai lần và QR cũ theo đúng hóa đơn.
- [x] Ba tác vụ riêng cho chốt kỳ, nhắc hạn và giao thông báo; IoT chậm không chiếm lịch nhắc. Bù kỳ bỏ lỡ lần lượt, lỗi một phòng không dừng phòng khác, báo BQL.
- [x] Nhắc khi phát hành, trước hạn một ngày/15 phút, tại hạn; quá hạn báo cả phòng và BQL. Outbox commit cùng dữ liệu tài chính; retry theo event ID ổn định; kiểm tra lại PAID trước khi gửi nhắc.
- [x] Chặn rời phòng tại tạo/duyệt/force complete/hoàn tất sau thanh toán/scheduler/cập nhật người ở trực tiếp trên giường. Chặn xóa phòng có lịch sử hóa đơn.
- [x] Quyết toán cuối phòng theo khoảng chưa tính; hỗ trợ xác nhận 0 đồng nếu mốc hiện tại đã chốt và không có khoảng mới; không bỏ ghi nhận tiền ngân hàng khi yêu cầu rời phòng còn bị chặn.

## 3. Web quản trị — đã làm

- [x] Mở rộng **Cấu hình điện nước** hiện có; không tạo màn cấu hình hệ thống riêng.
- [x] Trong thành viên phòng: xem đại diện, lịch sử, mốc khởi tạo, xác nhận xử lý công nợ.
- [x] Theo yêu cầu cập nhật: hoàn thiện Danh sách đăng ký, lọc tên sinh viên/đợt/phòng; BQL chỉ định trực tiếp nếu chưa có đại diện, xác nhận trước khi thay người; kiểm tra lại đại diện cũ dưới khóa phòng, không cần người mới chấp nhận chỉ định của BQL.
- [x] Trong Quản lý điện nước: chọn phòng, xem trước/phát hành, quyết toán cuối phòng và theo dõi hóa đơn.
- [x] Trong Thanh toán: truy cập hóa đơn/công nợ phòng, lọc phòng/quá hạn, xuất tất cả cột theo dữ liệu lọc bằng API Excel chung, tên file rõ nghĩa.
- [x] Nhãn Việt/Anh, màu semantic, DataTable/Pagination dùng chung, lỗi qua toast; các lỗi nghiệp vụ mới có ánh xạ dịch.

## 4. Sinh viên web và mobile — đã làm

- [x] Mở rộng màn điện nước: hóa đơn, tổng tiền, kỳ/hạn, trạng thái, đại diện và lịch sử bàn giao.
- [x] Chỉ đại diện được tạo QR; dùng giao diện QR có sẵn, polling và kiểm tra lại khi ứng dụng hoạt động trở lại.
- [x] Đề nghị/chấp nhận/từ chối/hủy bàn giao; server kiểm tra lại thành viên tại thời điểm thao tác.
- [x] Người đã chuyển/trả phòng vẫn xem được hóa đơn có snapshot thành viên của mình; người phòng khác không được đọc/đóng.

## 5. Kiểm chứng local — đã chạy

- [x] Server compile thành công.
- [x] **53 test server, 0 lỗi, 0 bỏ qua**: nghiệp vụ hóa đơn/QR/bàn giao/công nợ, worker, outbox, regression SePay/xác minh webhook/đơn giá, schema H2.
- [x] H2 riêng kiểm tra mapping/index/unique kỳ, optimistic version chống ghi đè và rollback hóa đơn cùng outbox. Không nạp Spring hoặc kết nối DB thật.
- [x] **7 test IoT, 0 lỗi**: đủ giờ, thiếu giờ, trùng giờ, ranh giới kỳ, reset, sai sản lượng và NaN.
- [x] Web: `npm run build`, `npm run lint` thành công.
- [x] Mobile: `npm run typecheck`, `npm run lint` thành công.
- [x] Có hướng dẫn chi tiết API, schema, khởi tạo dữ liệu và deploy trong [ROOM_UTILITY_BILLING.md](ROOM_UTILITY_BILLING.md).

## 6. Các vị trí mã nguồn

| Phân hệ | Vị trí chính |
|---|---|
| Server mới | `models/RoomUtility*`, `repository/RoomUtility*`, `dto/roomutility`, ba controller, `RoomUtilityService`, scheduler/config và outbox service |
| Server sửa | `SepayWebhookService`, `PaymentCodeGenerator`, `SepayReconciliationService`, `RoomCheckoutRequestService`, `RoomTransferRequestService`, `RoomService`, repository phòng/giường |
| Web mới | `features/room-utilities`, types và ánh xạ system text |
| Web tích hợp | Cấu hình điện nước, Quản lý điện nước, Thanh toán, thành viên phòng, điện nước sinh viên, i18n và cấu hình export |
| Mobile | `RoomUtilityService`, models, `RoomUtilityBills`, màn điện nước và QR hiện có, i18n |
| IoT | `UtilityIntervalRequest`, endpoint `interval-usage`, `UtilityIntervalCoverage` |

## 7. Vận hành sau khi triển khai — chưa chạy trên môi trường thật

1. Deploy IoT trước để có API khoảng thời gian.
2. Backup và cập nhật schema/server theo cơ chế `update` hoặc migration của môi trường; không dùng `create/create-drop` với DB thật.
3. Deploy web và phát hành bản mobile tương ứng.
4. BQL chỉ định đại diện, khởi tạo mốc chưa thu tiền cho mỗi phòng, công bố giá và chọn lịch có hiệu lực tương lai. Không tự suy diễn nợ cũ.
5. UAT trên staging: tài khoản BQL/đại diện/thành viên, lịch chạy thực, kết nối PostgreSQL/Mongo, webhook ngân hàng và thông báo thiết bị; kiểm tra giao diện ở mobile/desktop, theme và ngôn ngữ trước khi bật thu tiền chính thức.

## Giới hạn cần biết

Dữ liệu công tơ hiện theo giờ nên mốc quyết toán phải tròn giờ và có dữ liệu đầy đủ; sang giờ mới sẽ kiểm tra khoảng phát sinh tiếp theo. Không nội suy khoản chưa đo. Nếu biểu giá đổi giữa khoảng tính, cần BQL chốt tách tại mốc đổi giá thay vì áp một giá sai cho cả kỳ. H2 xác minh schema/transaction local, không thay thế UAT concurrency trên PostgreSQL. Không tuyên bố đã nhận webhook hoặc gửi push trên thiết bị thật. Chưa commit/push/deploy trong lần triển khai này.


### Cập nhật chỉ định đại diện từ đăng ký

Thêm `RegistrationRepresentativeController/Service/Dtos`, feature web `registration-applications` và thay trang chờ bằng danh sách thực. Bỏ nút chỉ định của BQL khỏi nhóm thành viên phòng để tập trung thao tác tại danh sách đăng ký. Không thêm bảng DB cho thay đổi này. Thêm regression cho chọn lần đầu, đổi người có xác nhận, xác nhận cũ và chọn người không ở phòng.

Kiểm chứng cập nhật danh sách đăng ký: server compile và 46 test liên quan đạt (29 ca nghiệp vụ phòng, schema/outbox/worker và regression webhook). Web build/lint được kiểm tra lại; chưa UAT trên dữ liệu thật.

Theo điều chỉnh tiếp theo: tên sinh viên dùng input; đợt và phòng dùng select có tùy chọn tất cả, lấy dữ liệu từ API options riêng theo quyền xem đăng ký; lọc theo ID chính xác.

Select đợt/phòng lấy danh mục trực tiếp qua repository đợt đăng ký và phòng; không phụ thuộc sự tồn tại của đơn đăng ký hay trang danh sách hiện tại.
