# Hóa đơn điện nước theo phòng — triển khai task 34

> Phần nhắc nhở, ân hạn, ghi lỗi, báo cáo tách trách nhiệm, tạm ngưng dịch vụ và kỷ luật đã được làm lại theo [PLAN_ROOM_UTILITY_VIOLATION_POLICY.md](PLAN_ROOM_UTILITY_VIOLATION_POLICY.md) (bản 3). Các mục về lịch chốt/hạn đóng và nhắc nhở bên dưới là mô tả của bản cũ; khi khác nhau thì theo plan bản 3.

## Phạm vi và nơi thao tác

- **Cấu hình điện nước hiện có** (`/utilities/tariffs`): mở nhóm “Lịch chốt và hạn thanh toán điện nước”. Chọn ngày 1–31, giờ 0–23, số ngày được thanh toán 1–60, giờ hết hạn, thời điểm hiệu lực tương lai và bật/tắt tự động. Ngày vượt số ngày của tháng dùng ngày cuối tháng. Tất cả mốc tài chính dùng múi giờ `Asia/Ho_Chi_Minh`, lưu timestamp UTC.
- **Danh sách đăng ký** (`/registrations/applications`): danh sách sinh viên đăng ký; tìm theo tên, đợt và phòng từ danh sách chọn. BQL có quyền `dang_ky.xu_ly` chọn sinh viên đang ở phòng làm đại diện. Phòng chưa có đại diện: chọn trực tiếp; đã có đại diện: xác nhận chuyển sang tên người mới. Backend đối chiếu đại diện cũ khi xác nhận để tránh ghi đè thao tác đồng thời. Chọn lại cùng người không tạo lịch sử/thông báo thừa.
- **Quản lý phòng → thành viên phòng**: xem đại diện/lịch sử, mốc đầu kỳ và phương án xử lý công nợ. Thao tác BQL chỉ định được đưa về danh sách đăng ký.
- **Quản lý điện nước → Hóa đơn điện nước phòng**: chọn phòng; khởi tạo mốc bắt đầu tính tiền một lần; chọn mốc chốt; xem trước số đo, tổng tiền và hạn; phát hành. Phòng một người có lựa chọn quyết toán cuối phòng.
- **Thanh toán → Hóa đơn điện nước phòng**: cùng danh sách hóa đơn, lọc phòng/quá hạn còn nợ, xuất Excel bằng API xuất chung. Không chia tiền phòng thành khoản nợ cá nhân.
- **Điện nước sinh viên trên web/mobile**: xem hóa đơn phòng, người đại diện, bàn giao/chấp nhận/từ chối/hủy; chỉ đại diện được tạo QR toàn bộ số tiền. Người từng ở trong snapshot kỳ vẫn được xem hóa đơn kỳ của mình sau khi chuyển/trả phòng.

## Khởi tạo dữ liệu hiện có

1. BQL xác định ngày/giờ bắt đầu tính bằng hệ thống mới cho từng phòng. Mốc này phải khớp khoảng số đo IoT hiện có và không bao gồm kỳ đã thu bằng hệ thống cũ. Không tự giả định mọi dữ liệu lịch sử đều chưa thu.
2. Chỉ định đại diện trong danh sách đang ở phòng.
3. Khởi tạo mốc đầu kỳ một lần. Sau khi có mốc, API không cho đặt lùi để thu lại kỳ đã chốt.
4. Tạo cấu hình có hiệu lực tương lai; kiểm tra giá điện và nước đã được công bố cho khoảng tính.
5. Xem trước một phòng có dữ liệu đầy đủ, phát hành và kiểm tra thông báo. Sau đó bật tự động nếu cần.

## Database

Bổ sung sáu bảng quan hệ:

| Bảng | Mục đích |
|---|---|
| `room_utility_account` | Đại diện, đề nghị bàn giao hiện tại, mốc đã chốt, xác nhận công nợ, optimistic version |
| `room_utility_schedule` | Các phiên bản lịch chốt và hạn thanh toán, có ngày hiệu lực |
| `room_utility_bill` | Hóa đơn phòng, snapshot thành viên/biểu giá, sản lượng, tiền, hạn, trạng thái, người trả, quyết toán cuối phòng |
| `room_utility_payment_attempt` | Mã QR riêng, người tạo, toàn bộ tiền, hạn QR và giao dịch ngân hàng |
| `room_utility_handover` | Lịch sử chỉ định, nhận bàn giao, xác nhận trách nhiệm công nợ |
| `room_utility_notification` | Outbox thông báo lưu trong cùng transaction với hóa đơn |

Bổ sung cột nullable `sepay_transactions.room_utility_bill_id` để đối soát các giao dịch hóa đơn phòng. Giữ API/bảng hóa đơn cá nhân hiện tại. Có unique constraint cho `(room_id, period_from, period_to)`, unique payment code và index theo trạng thái/hạn, phòng/kỳ. Các mutation khóa hàng phòng; thanh toán và nhắc nợ khóa hóa đơn.

Triển khai theo cơ chế schema của môi trường:

- Với môi trường đang dùng `spring.jpa.hibernate.ddl-auto=update`, để Hibernate tạo bảng/cột/index mới từ entity trong lần khởi động có kiểm soát. Kiểm tra log schema trước khi cho phép phát hành.
- Với môi trường `validate`, DBA tạo migration từ schema entities mới trên DB staging, rà soát rồi áp dụng trước khi chạy server. Không đổi production sang `create`/`create-drop`, không xóa bảng cũ và không chạy một script tạo bảng song song với `update`.
- H2 là dependency **test scope**; kiểm thử schema chạy `jdbc:h2:mem:roomutility`, không nạp Spring/.env/PostgreSQL/Mongo thật.
- Không tự chuyển hóa đơn cũ thành hóa đơn phòng, không tự khởi tạo nợ lịch sử. Backup dữ liệu trước lần triển khai schema thực tế.

## Hợp đồng API

Tất cả endpoint mới dùng **POST**, có JWT trừ API nội bộ IoT (device key). DTO response, không trả entity JPA.

### Lịch chốt

Prefix `/management/utility-tariffs/billing-schedule`; quyền ADMIN hoặc EMPLOYEE có `gia_dien_nuoc.quan_ly`.

- `/search`: `{}` → danh sách phiên bản lịch.
- `/configure`: `{ "closeDay":28, "closeHour":0, "paymentDays":7, "dueHour":17, "automaticIssue":true, "effectiveFrom":"2026-10-16T00:00:00+07:00" }`. Thời điểm ví dụ phải đổi thành tương lai khi thao tác. Cấu hình đã lưu được giữ lại làm lịch sử.

### BQL hóa đơn phòng

Prefix `/management/room-utilities`; quyền ADMIN hoặc EMPLOYEE có `hoa_don.quan_ly` hoặc `iot.quan_ly`.

- `/rooms`: `{}` → phòng và thông tin đại diện/mốc chốt.
- `/detail`, `/history`: `{ "roomId":"..." }`.
- `/assign`: `{ "roomId":"...", "studentId":"...", "confirmReplacement":true, "expectedRepresentativeId":"old-student-id" }`. Phòng chưa có đại diện dùng `confirmReplacement=false`. BQL được đổi trực tiếp sau xác nhận; vẫn bắt buộc sinh viên đang ở đúng phòng.
- `/initialize`: `{ "roomId":"...", "from":"..." }`, mốc quá khứ hoặc hiện tại, tròn giờ.
- `/confirm-debt`: `{ "roomId":"...", "note":"Phương án xử lý và xác nhận người tiếp tục phụ trách..." }`. Không đánh dấu hóa đơn đã trả, không tự miễn/xóa nợ. Sau khi có hóa đơn mới, thay đại diện hoặc có người rời phòng phải kiểm tra lại xác nhận.
- `/preview`, `/issue`: `{ "roomId":"...", "to":"...", "finalSettlement":false }`. Mốc chốt tròn giờ, sau mốc trước và không ở tương lai. Hóa đơn không sửa số tiền sau phát hành. Phát hành lại đúng kỳ trả hóa đơn đã có. `finalSettlement=true` chỉ cho phòng còn một người; nếu không phát sinh khoảng mới và mọi nợ đã trả, xác nhận kỳ quyết toán 0 đồng, không thu lại tiền.
- `/search`: `{ "roomId":null, "debtOnly":false }`. `debtOnly=true` trả hóa đơn chưa trả đã qua hạn.

### Sinh viên

Prefix `/student/room-utilities`, bắt buộc vai trò STUDENT:

- `/mine`: `{}` → thông tin phòng đang ở hoặc null.
- `/detail`, `/history`: `{ "roomId":"..." }`, chỉ thành viên hiện tại.
- `/search`: `{ "roomId":null, "debtOnly":false }`, lọc quyền ở server theo thành viên hiện tại hoặc snapshot kỳ.
- `/propose`: `{ "roomId":"...", "studentId":"..." }`, người đại diện đề nghị thành viên khác cùng phòng.
- `/accept`, `/reject`: `{ "roomId":"..." }`, chỉ người được đề nghị; kiểm tra lại cả hai người vẫn ở phòng.
- `/cancel`: `{ "roomId":"..." }`, người đại diện hiện tại hủy đề nghị.
- `/payment`: `{ "id":"bill-id" }`, trả định dạng QR chung; chỉ đại diện hiện tại, toàn bộ số tiền, tái sử dụng QR của cùng đại diện còn hạn.
- `/payment-status`: `{ "id":"bill-id" }` → `billStatus,attemptStatus,qrExpiresAt,serverTime`; chỉ thành viên được đọc hóa đơn. Web/mobile polling và kiểm tra lại khi ứng dụng hoạt động trở lại.

### IoT

`POST /api/sdms/v1/iot/telemetry/rooms/interval-usage`, header `X-Device-Key`, body `{ "roomCode":"A101", "from":"...", "to":"..." }`.

Khoảng `(from,to]` do bản ghi được đóng dấu ở **cuối giờ**. Response có `complete`, số giờ kỳ/số giờ điện/nước, chỉ số đầu/cuối, ID bản ghi nguồn và tổng sản lượng. Những dữ liệu này được lưu cùng snapshot tính tiền của hóa đơn. Đủ dữ liệu nghĩa là mọi giờ có đúng một bản ghi, liên tục cả timestamp và chỉ số cộng dồn, không âm/NaN/reset công tơ, sản lượng khớp hiệu chỉ số. Thiếu số đo hoặc đổi công tơ phải xử lý dữ liệu trước khi phát hành. Khoảng tối đa 366 ngày.

## Thanh toán, nhắc nợ và đối soát

- Dùng SePay và bộ xác minh webhook hiện có, không có API sinh viên tự đánh dấu đã trả.
- Mã hóa đơn phòng dùng namespace `paymentCodePrefix + 0 + 7 ký tự`; mã cũ không sinh ký tự 0, tránh va chạm giữa các bảng.
- Callback chỉ chấp nhận tiền vào đúng tài khoản/mã của hệ thống. Khóa hóa đơn, kiểm tra tiền bằng toàn bộ số tiền phải thu, lưu PAID một lần. Callback lặp bỏ qua theo ID giao dịch. Trả hai lần/sai tiền vào danh sách cần đối soát.
- QR cũ sau bàn giao hoặc sau hết hạn vẫn truy ngược đúng hóa đơn bất biến. Tiền thật về đủ được ghi nhận cho hóa đơn đó và lưu người tạo QR/người trả; không chuyển khoản tiền đó sang hóa đơn kỳ khác.
- Outbox được commit cùng thay đổi nghiệp vụ rồi worker gửi thông báo. Event ID ổn định, retry khi dịch vụ thông báo lỗi. Worker khóa/kiểm tra lại trạng thái hóa đơn trước khi gửi lời nhắc để bỏ qua hóa đơn đã trả.
- Ba tác vụ dùng scheduler riêng (không thay scheduler mặc định của các phân hệ khác), chạy mỗi 60 giây: phát hành khi tới lịch và đủ dữ liệu; bù các kỳ bỏ lỡ lần lượt; nhắc trước hạn một ngày, 15 phút, tại hạn; quá hạn báo cả phòng và BQL. Lỗi chốt một phòng không dừng các phòng còn lại; BQL nhận thông báo phòng cần xử lý, tối đa một sự kiện/phòng/ngày.
- Khi tắt server qua một mốc nhắc, scheduler gửi mốc còn có ý nghĩa hiện tại, không dồn lại mọi lời nhắc quá khứ.
- Endpoint đối soát hiện có nhận `targetType=ROOM_UTILITY`, liên kết hóa đơn phòng và số tiền mong đợi. “Đã xử lý đối soát” là ghi nhận cách xử lý giao dịch, không tự đổi hóa đơn sang đã trả khi số tiền không khớp.

## Chuyển/trả phòng

Kiểm tra khi tạo yêu cầu, duyệt, force complete, hoàn tất sau thanh toán cá nhân, scheduler trả phòng và cập nhật người ở trực tiếp trên giường. Người đại diện còn bạn cùng phòng phải bàn giao được chấp nhận. Phòng còn nợ yêu cầu BQL ghi phương án và xác nhận người phụ trách trước khi duyệt/hoàn tất. Người cuối phải có hóa đơn quyết toán cuối phòng đã thanh toán và mốc chốt thuộc giờ công tơ hiện tại; sang giờ mới thì kiểm tra lại khoảng phát sinh. Khi thực sự rời, dọn vai trò đại diện cũ và làm mất hiệu lực xác nhận công nợ.

**Độ phân giải đo hiện tại là theo giờ:** màn hình yêu cầu mốc tròn giờ và chỉ dùng các khoảng đo đã đầy đủ. BQL đối chiếu mốc bàn giao theo giờ đó. Tính tới từng phút/giây hoặc chụp chỉ số tức thời cần thiết bị/API đo tức thời bổ sung; bản triển khai này không nội suy số tiền cho khoảng chưa có số đo.

Nếu sinh viên đã trả xong một hóa đơn cá nhân nhưng ràng buộc điện nước chưa đạt, vẫn ghi nhận khoản tiền đã về; giữ yêu cầu chuyển/trả ở trạng thái chờ xử lý. Không rollback callback ngân hàng chỉ vì chưa được rời phòng.

## Triển khai và xác minh

Thứ tự: IoT có API khoảng → schema/server → web → bản mobile. Giữ nguyên cấu hình SePay/device key hiện có; không thêm secret vào mã nguồn. Sau khi deploy, BQL khởi tạo các phòng theo hướng dẫn trên.

Kiểm thử local gồm unit nghiệp vụ, regression SePay/đơn giá, schema H2, interval coverage IoT, web build/lint, mobile typecheck/lint. Không chạy test nạp ứng dụng với DB thật. Việc nhận callback từ ngân hàng thật, push notification trên thiết bị và UAT trên dữ liệu triển khai phải thực hiện trên môi trường staging trước khi bật thu tiền chính thức.


## Bổ sung: chỉ định từ danh sách đăng ký

Yêu cầu cập nhật: BQL tự chọn và đổi đại diện tại danh sách đăng ký, không cần sinh viên mới chấp nhận thao tác chỉ định của BQL. Luồng sinh viên tự đề nghị bàn giao vẫn giữ yêu cầu người nhận chấp nhận.

- `POST /management/registrations/representatives/search`: quyền `dang_ky.xem` hoặc ADMIN; body `{ "page":0,"size":20,"studentName":"...","campaign":"...","room":"..." }`, `campaign`/`room` là ID từ select, lọc chính xác theo ID và phân trang ở server. Response gồm tên/mã sinh viên, đợt, phòng/giường, trạng thái đăng ký, đại diện hiện tại và điều kiện đang ở phòng.
- `POST /management/registrations/representatives/assign`: quyền `dang_ky.xu_ly` hoặc ADMIN; body assignment phía trên. Tên hiển thị trong hộp xác nhận lấy từ dòng đăng ký; server khóa phòng và kiểm tra lại thành viên/đại diện cũ.
- Sau đổi người: xóa đề nghị bàn giao cũ, làm mất hiệu lực xác nhận công nợ, ghi lịch sử/audit và thông báo toàn phòng. Không đổi tiền/trạng thái của hóa đơn đã có.
- Ba trường tìm kiếm theo quy chuẩn `SearchToolbar`: input tên sinh viên trên thanh chính; select đợt và phòng trong tìm kiếm nâng cao, có chip bộ lọc đang áp dụng.

`POST /management/registrations/representatives/options` (quyền xem đăng ký) trả danh mục đợt/phòng từ DB, kể cả chưa có đơn đăng ký, dùng cho hai select; có lựa chọn tất cả. Không lấy tùy chọn từ riêng trang hiện tại của bảng.

Select đợt/phòng lấy danh mục trực tiếp qua repository đợt đăng ký và phòng; không phụ thuộc sự tồn tại của đơn đăng ký hay trang danh sách hiện tại.
