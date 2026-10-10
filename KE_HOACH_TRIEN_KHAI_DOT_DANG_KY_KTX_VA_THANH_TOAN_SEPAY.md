# Rà soát kế hoạch cấu hình đợt đăng ký KTX

> **Cập nhật mới nhất (ưu tiên hơn mọi nội dung bên dưới):** đợt đăng ký **không còn** năm học, học kỳ, kỳ lưu trú (`stayStart/stayEnd`), chế độ và hạn thanh toán (`paymentMode`, `paymentWindowMinutes`, `paymentDeadline`). Thời gian nhận phòng (`checkInStart`, `checkInEnd`) chuyển từ cấp đợt xuống **từng đối tượng đăng ký** (`audiences`), nhưng mỗi đợt hiện chỉ được cấu hình đúng một nhóm mã `ALL` (chưa suy ra nhóm sinh viên từ hồ sơ học tập). Sinh viên gọi `POST /student/registration-campaigns/current` để biết đợt đang mở hoặc đợt sắp diễn ra gần nhất; nếu chưa tới giờ thì trang Đăng ký KTX hiện "Chưa tới đợt đăng ký, đợt đăng ký gần nhất bắt đầu từ ngày ... đến ngày ...". **`POST /student/registrations` (đặt giường) đã được ràng buộc theo đợt**: bắt buộc `campaignId`, BE tự khóa bản ghi đợt và kiểm tra lại đợt đang mở, phạm vi tòa và chỉ tiêu còn trống trước khi cho giữ giường. Chi tiết API xem `FE_REGISTRATION_CAMPAIGN_INTEGRATION.md`. Các phần nói về hạn thanh toán của đợt trong tài liệu này chỉ còn giá trị tham khảo cho luồng SePay.

## Tiến độ triển khai theo commit

- **Đã commit:** nền dữ liệu Hibernate cho đợt đăng ký và API quản lý dùng POST. Tạo đợt hợp lệ có hiệu lực ngay, trạng thái `UPCOMING`/`OPEN`/`CLOSED` tính theo giờ máy chủ; không có nháp hay công bố.
- **Phần giao diện quản lý đang thực hiện:** thay dữ liệu mẫu bằng POST tìm kiếm/phân trang, xem chi tiết, tạo, sửa trước giờ mở, đóng sớm và hủy khi chưa có đơn. BE trả thêm `hasRegistrations` để UI ẩn thao tác sửa/hủy khi đã từng có đơn, kể cả đơn hết hạn không còn chiếm chỉ tiêu. Form có hạn thanh toán, thời gian nhận phòng, phạm vi tòa và phân bổ chỉ tiêu. Tab lịch dùng cùng trang dữ liệu đã tìm kiếm; tự tải lại mỗi phút để cập nhật trạng thái theo giờ.
- **Chưa triển khai:** ràng buộc đợt khi sinh viên chọn giường, xác định nhóm sinh viên từ hồ sơ, thu hồi đơn quá hạn, SePay và sự kiện thanh toán. Không nhận tiền thật cho luồng đăng ký này trước khi các phần đó hoàn tất.
- **Phân quyền API:** `/management/registration-campaigns/**` chỉ cho `ADMIN` hoặc `EMPLOYEE` có `dot_dang_ky.quan_ly`; frontend cũng bảo vệ route/menu bằng quyền này. BE kiểm tra quyền trên controller, không dựa vào việc ẩn nút ở giao diện. Quy chuẩn chung của BE được ghi tại `PROJECT_RULES.md`.
- **Quy ước method:** toàn bộ API nghiệp vụ của BE hướng tới HTTP `POST`, gồm cả API đọc dữ liệu và webhook. API đợt đăng ký mới đã theo quy ước này; các API cũ dùng method khác cần chuyển cùng frontend và các client liên quan theo từng phần, tránh cắt luồng đang deploy.

> **Kết luận:** Kế hoạch cũ ở phía dưới có đúng ý tưởng tạo đợt, giữ giường, hạn thanh toán và nhận phòng, nhưng **chưa đủ chính xác để triển khai nguyên trạng**. Các quyết định và thứ tự thực hiện trong phần rà soát này được ưu tiên nếu khác bản cũ. Theo quyết định mới: **không có nháp hay bước công bố; tạo đợt hợp lệ là lưu cấu hình ngay và tự mở theo giờ đã chọn**.

## A. Đối chiếu code và màn hình hiện tại

- `RegistrationCampaignsPage.tsx` đang dùng `MOCK_REGISTRATION_CAMPAIGNS`; các nút lưu nháp/công bố cũ chỉ cập nhật state của trình duyệt và cần thay bằng một thao tác tạo đợt. Màn hình hiện có danh sách, timeline, lọc, phân trang, modal chi tiết và **phân bổ chỉ tiêu theo nhóm năm học**. Bản nháp bên dưới bỏ sót phần phân bổ này.
- Phần nền dữ liệu đợt đã được commit; API quản lý được triển khai ở pha kế tiếp. `RegistrationService.create()` hiện cho chọn giường `AVAILABLE` bất kỳ lúc nào, giữ giường `RESERVED`, tạo đơn `PENDING_PAYMENT`, hạn thanh toán chung 24 giờ. `getMine()` chỉ thu hồi đơn hết hạn khi sinh viên mở trang; không có tác vụ nền thu hồi chủ động.
- `POST /student/registrations/{id}/payment` hiện do chính sinh viên gọi và ngay lập tức chuyển đơn thành `APPROVED`, giường thành `OCCUPIED`, tạo hồ sơ lưu trú và biên bản nhận phòng. **Đây chưa phải bằng chứng tiền đã vào tài khoản.** Không mở đợt thu tiền thật với endpoint này.
- Nhận phòng hiện là luồng biên bản `CheckInService.submit()` do sinh viên thực hiện. Không mô tả là cán bộ đã trao chìa khóa hoặc thẻ từ đã kích hoạt nếu chưa có hành động tương ứng trong hệ thống.
- Dự án dùng PostgreSQL/JPA với `spring.jpa.hibernate.ddl-auto=update` (production mặc định `${JPA_DDL_AUTO:update}`). Hibernate tạo bảng và cột mới từ entity khi BE khởi động; bước này không cần script tạo bảng riêng. Trước khi deploy production cần backup và kiểm tra schema Hibernate tạo trên staging. Nếu môi trường đặt `JPA_DDL_AUTO=validate`, phải quản lý schema bằng migration trước khi chạy. `RegistrationStatus` hiện có `PENDING_PAYMENT`, `PAID`, `APPROVED`, `REJECTED`, `CANCELLED`, `EXPIRED`; tác vụ trong bản nháp không được đổi đơn quá hạn thành `CANCELLED` rồi gọi đó là `EXPIRED`.

## B. Luồng nghiệp vụ nên triển khai

1. **Cấu hình và tạo đợt:** quản lý nhập đầy đủ thông tin rồi tạo đợt; BE kiểm tra hợp lệ và lưu cấu hình ngay. Mã đợt duy nhất do BE sinh; lưu tên, năm học, học kỳ, khoảng đăng ký, kỳ ở, thời gian nhận phòng, phạm vi giường được mở, tổng chỉ tiêu và cấu hình thanh toán. Giữ phân bổ nhóm như UI hiện có: giờ mở/đóng và chỉ tiêu từng nhóm; tổng nhóm bằng tổng chỉ tiêu. BE xác định nhóm của sinh viên từ dữ liệu học tập đáng tin cậy, không nhận nhóm tự khai từ client. Cần chốt cách suy ra năm học từ `enrollmentDate`, và xử lý hồ sơ thiếu/trường hợp đặc biệt trước khi bật ràng buộc nhóm. Nếu không cần phân nhóm, đổi UI về một nhóm “Tất cả”.
2. **Trạng thái đợt:** lưu mốc hủy hoặc đóng sớm nếu có. `UPCOMING`, `OPEN`, `CLOSED` tính bằng thời gian máy chủ tại lúc đọc và lúc POST đăng ký, không phụ thuộc cron mở cổng. Đợt đóng nhận đơn mới, nhưng đơn cũ vẫn được thanh toán đến hạn riêng. Có thể đóng sớm; hủy đợt có đơn đã thanh toán cần quy trình xử lý tiền và thông báo, không xóa dữ liệu lịch sử.
3. **Kiểm tra khi tạo:** `registrationStart < registrationEnd`, `stayStart < stayEnd`, `checkInStart < checkInEnd`; hạn thanh toán cố định phải còn hiệu lực với toàn bộ thời gian nhận đơn. Chỉ tiêu không vượt quá chỗ đủ điều kiện theo phạm vi, song số giường thực tế có thể thay đổi và luôn phải được kiểm tra lại lúc đặt. Mọi giờ nhập/hiển thị theo `Asia/Ho_Chi_Minh`, lưu `timestamptz` theo UTC.
4. **Đăng ký:** sinh viên xem đợt/nhóm áp dụng rồi chọn giường. Trong cùng giao dịch, BE kiểm tra quyền, đợt đang mở, nhóm đủ điều kiện, chưa có đơn/hồ sơ ở xung đột, chỉ tiêu đợt/nhóm, phạm vi giường và trạng thái giường. Khóa hoặc cập nhật có điều kiện để hai sinh viên không giữ cùng giường hay vượt chỗ cuối. Tạo đơn `PENDING_PAYMENT`, giường `RESERVED`, lưu `campaign_id` và snapshot hạn thanh toán/giá/kỳ ở.
5. **Hạn thanh toán:** ba chế độ là số phút từ lúc đặt (`IMMEDIATE`), số giờ từ lúc đặt (`HOURS_AFTER_BOOKING`), hoặc mốc cố định (`SPECIFIC_DEADLINE`). BE tính tại lúc tạo đơn; đổi cấu hình đợt không đổi hạn của đơn cũ. Form cần hiện ví dụ hạn thanh toán nếu đặt ở đầu/cuối đợt, và nói rõ hạn có thể sau giờ đóng đăng ký.
6. **Thanh toán:** chỉ xác nhận sau callback nhà cung cấp đã kiểm chữ ký/số tiền/mã đơn, hoặc thao tác xác nhận thu tiền có chứng từ của nhân viên được phân quyền. Xử lý callback lặp bằng idempotency. Client không được tự gọi API để đánh dấu đã trả tiền. Khi xác nhận, chuyển sang `APPROVED` theo model hiện có; chỉ dùng `PAID` nếu có bước nghiệp vụ trung gian thật.
7. **Quá hạn và nhận phòng:** tác vụ nền thu hồi `PENDING_PAYMENT` quá hạn, chuyển `EXPIRED`, chỉ nhả giường mà đúng đơn đó còn giữ, giảm số đang chiếm chỗ; giao dịch phải xử lý đúng khi callback thanh toán đến cùng lúc. Sau thanh toán, `APPROVED` chưa đồng nghĩa đã đến KTX. Số “đã nhận phòng” chỉ tính khi biên bản hoàn tất. No-show cần nhắc/gia hạn/quyết định của cán bộ và quy trình hoàn tiền; không tự nhả giường đã trả tiền.

## C. Dữ liệu, API và quyền

- Thêm `registration_campaigns` và `registration_campaign_audiences` (nhóm, khoảng giờ, chỉ tiêu); thêm `registrations.campaign_id` nullable để giữ đơn lịch sử. Đơn mới sau khi áp dụng đợt phải có campaign. Không xóa hoặc `ON DELETE SET NULL` đợt đã có đơn; cần lịch sử để đối soát.
- Định nghĩa thống kê: **đã đăng ký/đang dùng chỉ tiêu** = đơn `PENDING_PAYMENT` + đơn đã thanh toán còn hiệu lực; **đã xác nhận** = thanh toán đã xác minh; **đã nhận phòng** = biên bản hoàn tất. Số hết hạn/hủy báo riêng. Nếu lưu counter để tăng tốc, cập nhật atomically và có đối soát; không tăng `total_quota` khi đơn hết hạn.
- API quản lý mới dùng POST theo quy ước mong muốn: `/management/registration-campaigns/search`, `/details`, tạo đợt, `/{id}/update` (chỉ khi còn sắp diễn ra và chưa có đơn), `/{id}/close`, `/{id}/cancel`. Không có API nháp hoặc công bố. Search cần phân trang BE, lọc tên/mã, năm học, học kỳ, trạng thái, ngày; timeline dùng cùng dữ liệu. Trả lỗi validation cụ thể cho form.
- API sinh viên: POST lấy đợt đủ điều kiện và mở rộng `POST /student/registrations` hiện có với `campaignId`. BE tự tính nhóm/quyền và kiểm tra lại chỗ lúc nộp. Đồng hồ đếm ngược ở FE chỉ để hiển thị, BE quyết định hết hạn.
- Quyền quản lý: `ADMIN` hoặc `EMPLOYEE` có `dot_dang_ky.quan_ly`; quyền sinh viên: `STUDENT` có `dang_ky.xem`. Cân nhắc tách quyền xem và quyền tạo/sửa/hủy nếu nhân viên chỉ được xem. Ghi audit khi tạo, sửa, đóng, hủy.
- Với `ddl-auto=update`, deploy entity để Hibernate tạo bảng/cột mới, rồi kiểm tra schema thực tế trên staging: khóa ngoại, unique, index, nullability và dữ liệu cũ. Hibernate `update` không thay thế việc quản lý mọi thay đổi schema phức tạp; nếu sau này cần ràng buộc hoặc backfill ngoài khả năng tự cập nhật, tạo migration riêng lúc đó. Không gán đơn lịch sử vào đợt chỉ vì trùng ngày. Trước production: backup, thử startup trên staging và có phương án rollback.

## D. Trải nghiệm màn hình và thứ tự làm

- Giữ bố cục trong ảnh: danh sách, lịch, bộ lọc, phân trang, xem chi tiết, menu thao tác. Thay mock bằng dữ liệu thật; có trạng thái tải/lỗi/rỗng. Form thêm phạm vi giường, thời hạn thanh toán, giờ nhận phòng và cảnh báo chỉ tiêu vượt giường khả dụng; giữ phân bổ nhóm nếu nghiệp vụ nhóm được xác nhận. Form chỉ có nút **Tạo đợt đăng ký**. Menu chỉ hiện thao tác hợp lệ, nêu tác động khi đóng/hủy.
- Chi tiết đợt nên hiện số chờ thanh toán, đã thanh toán, đã nhận phòng, hết hạn/hủy và đơn liên quan. Phần sinh viên hiện giờ mở/đóng, chỗ còn lại, hạn thanh toán từng đơn, trạng thái nhận phòng.
- Thứ tự: (1) chốt quy tắc nhóm/phạm vi/tiền thật/người xác nhận nhận phòng; (2) model, repository, kiểm tra Hibernate tạo schema trên staging, rồi DTO/service/API quản lý; (3) nối UI quản lý; (4) tích hợp vào đặt giường và thu hồi quá hạn; (5) tích hợp xác nhận tiền thật và nhận phòng; (6) thử end-to-end trên staging. Không coi màn cấu hình hoàn thành khi sinh viên vẫn đăng ký được ngoài đợt.
- Kiểm thử tối thiểu: đúng ranh giới giờ mở/đóng và múi giờ, nhóm không đủ điều kiện, chỉ tiêu/giường hết, hai POST cùng giường/chỗ cuối, callback thanh toán lặp/sát hạn, đơn hết hạn không nhả giường đã thanh toán, quyền ADMIN/EMPLOYEE/STUDENT, tạo/đóng/hủy đợt và đơn cũ.

## E. WebSocket: phần nào cần, phần nào không

**Nguyên tắc:** POST/DB là nơi quyết định nghiệp vụ và lưu trạng thái; WebSocket chỉ đẩy sự kiện sau khi giao dịch DB đã commit để màn hình cập nhật nhanh. Khi mở trang, tải lại trang hoặc kết nối lại, FE phải gọi API lấy trạng thái mới nhất. Mất socket không được làm mất đơn, mất tiền, sai chỉ tiêu hay kẹt giường.

| Phần                                                   | Kênh chính                                                                                       | Có dùng socket?                              | Cách dùng thực tế                                                                                                                                                                                                                                                                                                                                     |
| ------------------------------------------------------ | ------------------------------------------------------------------------------------------------ | -------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Tạo/sửa, đóng/hủy đợt                    | POST + DB                                                                                        | Có thể, không bắt buộc                       | Nếu nhiều quản lý cùng mở màn hình, đẩy sự kiện `CAMPAIGN_CHANGED` để các máy gọi lại API danh sách/chi tiết. Không gửi cả dữ liệu nhạy cảm qua topic chung.                                                                                                                                                                                          |
| Mở/đóng cổng theo giờ                                  | BE kiểm tra đồng hồ máy chủ ở mỗi POST                                                           | Không bắt buộc                               | FE hiển thị đồng hồ đếm ngược, đến mốc thì gọi lại API. Có thể đẩy sự kiện để cập nhật sớm, nhưng không được dựa vào socket/cron để chặn hoặc cho phép đăng ký.                                                                                                                                                                                       |
| Danh sách, bộ lọc, phân trang, tab lịch                | POST search + DB                                                                                 | Không                                        | Lấy snapshot chuẩn từ BE. Đẩy mọi thay đổi bộ lọc qua socket làm phức tạp và tốn kết nối.                                                                                                                                                                                                                                                             |
| Sơ đồ giường/chỉ tiêu còn lại khi nhiều người cùng đặt | POST giữ chỗ + khóa DB                                                                           | Nên có nếu lượng người đăng ký đồng thời cao | Sau commit giữ/nhả giường, đẩy sự kiện `AVAILABILITY_CHANGED` theo phạm vi đợt/phòng để client đang xem tải lại dữ liệu; hiển thị “vừa hết chỗ” khi POST trả `409`. Số trên socket chỉ để cập nhật UI, không thay kiểm tra ở BE. Có thể bắt đầu bằng refresh định kỳ khi quy mô nhỏ.                                                                  |
| Thanh toán đăng ký KTX                                 | POST tạo giao dịch; callback/webhook xác thực từ nhà cung cấp hoặc xác nhận thu tiền có chứng từ | **Nên có** cho UX                            | Sau khi BE xác minh tiền và commit `APPROVED`, đẩy `PAYMENT_CONFIRMED` vào **hàng đợi riêng của sinh viên**; FE đóng màn chờ, tải lại đơn/biên lai. Nếu hết hạn/thất bại, đẩy trạng thái tương ứng. Socket **không nhận yêu cầu “đã trả tiền” từ client** và không thay webhook/đối soát ngân hàng. Khi mất kết nối, FE gọi API trạng thái giao dịch. |
| Nhận phòng, no-show và thông báo                       | POST nghiệp vụ + DB                                                                              | Tùy nhu cầu                                  | Dùng thông báo cá nhân đã có để báo lịch nhận phòng hoặc kết quả xử lý; cán bộ vẫn phải đối chiếu và xác nhận thực tế.                                                                                                                                                                                                                                |
| Báo cáo, lịch sử, thống kê nhiều tháng                 | POST + DB                                                                                        | Không                                        | Truy vấn theo yêu cầu, có thể refresh khi người dùng thao tác.                                                                                                                                                                                                                                                                                        |

### Tận dụng hạ tầng hiện có và ràng buộc kỹ thuật

- BE đã có STOMP ở `/ws`, broker `/queue` và `/topic`, kênh cá nhân `/user/queue/notifies`; FE đã có client tự nối lại cho thông báo. Ưu tiên phát sự kiện thanh toán qua thông báo cá nhân hiện có hoặc thêm `/user/queue/registration-payments`, tránh mở một socket khác cho cùng người dùng. Chỉ phát sau commit; nếu cần bảo đảm phát dù server chết ngay sau commit, dùng transactional outbox hoặc hàng đợi bền.
- `WebSocketConfig` hiện xác thực token lúc `CONNECT`; trước khi thêm topic quản lý/đợt, cần kiểm tra quyền cả lúc `SUBSCRIBE` (role và permission), giới hạn topic theo người dùng/phạm vi. Kênh thanh toán không được phát số tiền và mã đơn của sinh viên lên topic công khai. Token hết hạn/đăng xuất phải ngắt hoặc từ chối kết nối phù hợp.
- Broker hiện là simple broker trong tiến trình BE. Nếu deploy nhiều instance, cần cơ chế fan-out dùng broker chung hoặc chọn refresh API/polling thay vì giả định mọi client đều nhận sự kiện từ instance khác. FE nên xử lý sự kiện lặp, sai thứ tự bằng `eventId`/`version`, sau reconnect tải snapshot từ API.
- `PaymentModal.tsx` hiện tự tạo hình QR bằng pattern giao diện và có nút xác nhận; đó chưa phải QR thanh toán được ngân hàng/cổng thanh toán cấp. Kế hoạch thanh toán thật phải thay bằng mã/giao dịch hợp lệ và chỉ hiện thành công sau xác minh từ BE. Thời gian đếm trên modal lấy từ `paymentDeadline` của đơn do BE trả về, không dùng bộ đếm cố định trong FE.

## F. Tích hợp SePay cho tiền đăng ký KTX

> **Đã chốt phương án B và thay thế bằng `KE_HOACH_THANH_TOAN_DANG_KY_KTX_SEPAY_QR.md`** (QR 15 phút, giữ chỗ 24 giờ, webhook HMAC, realtime). Nội dung dưới đây chỉ còn giá trị tham khảo.

**Cần chọn một trong hai sản phẩm SePay trước khi code checkout:**

| Phương án                      | Trải nghiệm                                                                                                             | Nguồn xác nhận tiền                                                                        | Phù hợp khi                                                                                     |
| ------------------------------ | ----------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------- |
| **A. Cổng thanh toán SePay**   | Sinh viên bấm thanh toán và chuyển sang trang checkout của SePay (QR/chuyển khoản và các phương thức merchant được bật) | IPN của Cổng thanh toán, đối chiếu đơn/giao dịch                                           | Muốn SePay quản lý màn checkout; luồng đơn hàng có `merchant`, chữ ký và `order_invoice_number` |
| **B. VietQR + SePay Webhooks** | Giữ modal trong UI KTX, thay QR giả bằng VietQR có số tiền và mã chuyển khoản duy nhất                                  | Webhook giao dịch **tiền vào** của tài khoản ngân hàng đã liên kết; đối soát API giao dịch | Muốn sinh viên quét QR ngay trong modal hiện tại                                                |

**Không trộn IPN của A với webhook biến động số dư của B.** Hai sản phẩm có payload, khóa xác thực, cấu hình và môi trường thử khác nhau. Kế hoạch chung dưới đây áp dụng cho cả hai; tiểu mục A/B chỉ triển khai theo lựa chọn đã chốt. Tài liệu chính thức: [Cổng thanh toán và form checkout](https://developer.sepay.vn/vi/cong-thanh-toan/API/don-hang/form-thanh-toan), [IPN Cổng thanh toán](https://developer.sepay.vn/vi/cong-thanh-toan/IPN), [VietQR](https://developer.sepay.vn/vi/tien-ich-khac/tao-qr-code), [Webhooks giao dịch](https://developer.sepay.vn/vi/sepay-webhooks/tich-hop-webhook).

### F.1. Phần chung cần làm trong BE

1. Sau khi đơn đăng ký giữ giường thành công, BE tạo `registration_payment_attempts` với `id`, `registration_id`, `provider=SEPAY`, `mode`, `amount_vnd`, `currency=VND`, `payment_code`/`invoice_number` **duy nhất**, `status=PENDING`, `expires_at`, `provider_transaction_id`, `paid_at`, `created_at`. Tiền và hạn lấy từ snapshot của đơn, FE không gửi số tiền tùy ý. Mỗi lần thử lại phải có attempt riêng hoặc tái sử dụng attempt còn hạn theo quy tắc rõ; một đơn chỉ được xác nhận thanh toán một lần.
2. `POST /student/registrations/{id}/payment-init` kiểm tra sinh viên sở hữu đơn, đơn còn `PENDING_PAYMENT`, giường còn được giữ, chưa quá hạn. Trả thông tin checkout của A hoặc QR của B. `POST /student/registrations/{id}/payment-status` trả trạng thái từ DB để FE dùng khi tải lại/kết nối socket mất. Không đưa khóa SePay vào FE.
3. Endpoint nhận IPN/webhook là **POST HTTPS công khai** và được `permitAll` đúng **một path** trong `SecurityConfig`, vì SePay không dùng JWT của sinh viên. Chính endpoint này phải xác thực bí mật/chữ ký riêng của SePay, kiểm tra payload, chống phát lại/trùng và giới hạn kích thước; không mở `/student/**` hoặc `/management/**` công khai. Secret đặt trong biến môi trường/secret manager, không commit `.env` thật hay log giá trị.
4. Lưu payload/event và transaction ID của SePay với unique constraint. Trong một giao dịch DB, khóa attempt/registration/bed; chỉ xử lý trạng thái hợp lệ, so sánh mã đơn, `VND`, số tiền chính xác và giao dịch thành công. Callback trùng trả thành công nhưng không tạo thêm hồ sơ, biên lai hoặc cộng counter lần nữa. Không dựa riêng vào redirect trang success, nút “Tôi đã thanh toán”, ảnh chụp màn hình hoặc frame socket.
5. Sau commit thanh toán thành công, gọi một hàm hoàn tất đăng ký dùng chung để chuyển `APPROVED` và cập nhật giường/hồ sơ theo chính sách đã chốt. Phát notification/socket riêng cho sinh viên, và sự kiện cập nhật chỉ tiêu cho màn quản lý. Tránh gửi socket trước commit.
6. Xử lý giao dịch đến sát/sau hạn: khóa cùng bản ghi với scheduler thu hồi. Cần chốt một khoảng chờ đối soát ngắn sau `paymentDeadline` trước khi nhả giường nếu webhook/IPN có thể trễ; khoảng này phải có giới hạn và hiện đúng cho sinh viên. Nếu tiền được phát hiện **sau khi giường đã nhả/cấp cho người khác**, không tự chiếm lại; đánh dấu `REVIEW_REQUIRED` để nhân viên xử lý chỗ thay thế/hoàn tiền. Giao dịch thiếu mã, sai tiền, chuyển hai lần, hoặc trả tiền sau khi đơn `EXPIRED` cũng vào hàng đối soát, không bỏ mất tiền. Chốt chính sách số tiền thiếu/thừa: giai đoạn đầu không tự xác nhận, xử lý thủ công có audit.
7. Tác vụ đối soát định kỳ và màn quản lý đối soát: giao dịch SePay có tiền nhưng chưa có attempt, attempt chờ lâu, webhook/IPN lỗi, hoàn tiền. Retry có kiểm soát; không truy vấn SePay mỗi giây cho từng sinh viên. Dữ liệu thanh toán, biên lai và audit phải xem lại được sau nhiều năm.

### F.2. Nếu chọn A — Cổng thanh toán SePay

- Đăng ký merchant/sandbox trên SePay, lấy `MERCHANT ID` và `SECRET KEY` riêng từng môi trường; cấu hình IPN URL HTTPS và các URL trả về success/error/cancel. BE tạo payload `order_amount`, `merchant`, `currency=VND`, `operation=PURCHASE`, `order_description`, `order_invoice_number` duy nhất và callback URLs; ký HMAC-SHA256 **đúng thứ tự trường mà tài liệu checkout quy định**. Form POST sang `https://pay.sepay.vn/v1/checkout/init` khi live; sandbox dùng endpoint do SePay cấp. Khóa ký chỉ ở BE. [Tài liệu tạo checkout](https://developer.sepay.vn/vi/cong-thanh-toan/API/don-hang/form-thanh-toan).
- FE rời modal QR giả, chuyển sang checkout của SePay. Khi quay về URL thành công/thất bại/hủy, chỉ hiện “Đang xác minh” và gọi BE lấy `payment-status`; redirect không chốt đơn. Có thể nhận socket để chuyển sang “Đã thanh toán” ngay khi IPN xử lý xong.
- BE nhận `POST /integrations/sepay/payment-ipn`; chọn kiểu xác thực `SECRET_KEY` trên merchant và so sánh header `X-Secret-Key` an toàn, sau đó kiểm tra `notification_type=ORDER_PAID`, `order_status=CAPTURED`, `transaction_status=APPROVED`, mã hóa đơn, `transaction.id`, VND và số tiền. `TRANSACTION_VOID`/hoàn tiền đi luồng xử lý riêng, không tự xóa đăng ký. Trả phản hồi theo hợp đồng IPN của SePay. [Tài liệu IPN](https://developer.sepay.vn/vi/cong-thanh-toan/IPN).

### F.3. Nếu chọn B — VietQR trong modal + SePay Webhooks

- Liên kết tài khoản ngân hàng với SePay. Tạo mã thanh toán riêng cho **mỗi attempt**, ví dụ `KTX` + chuỗi chữ/số ngắn duy nhất; cấu hình tiền tố, độ dài và nhận diện mã trên SePay, kiểm tra webhook trả đúng trường `code`. Không dùng `REG-...` tùy tiện vì bộ tách mã của SePay cần mẫu đã khai báo. QR chứa ngân hàng, tài khoản/VA đúng quy tắc ngân hàng, số tiền VND và nội dung có mã attempt; BE tạo dữ liệu, FE hiển thị VietQR thật. [Cấu hình mã thanh toán](https://developer.sepay.vn/vi/sepay-webhooks/cau-hinh-ma-thanh-toan), [tạo VietQR](https://developer.sepay.vn/vi/tien-ich-khac/tao-qr-code).
- Dashboard SePay: tạo webhook loại **tiền vào**, chỉ tài khoản nhận tiền của KTX, JSON, lọc tiền tố `KTX`, bật retry, chọn **HMAC-SHA256**. BE nhận `POST /integrations/sepay/bank-webhook`, xác thực `X-SePay-Signature` trên `{timestamp}.{raw_body}` bằng secret và so sánh constant time; kiểm tra `X-SePay-Timestamp` tránh phát lại. Sau đó so sánh `id` giao dịch duy nhất, `transferType=in`, `accountNumber`, `code`, `transferAmount` và attempt còn hợp lệ. Chỉ phản hồi `200/201` với `{"success":true}` khi đã nhận/lưu bền vững; SePay sẽ gửi lại khi thất bại. [Xác thực webhook](https://developer.sepay.vn/vi/sepay-webhooks/xac-thuc), [payload và phản hồi](https://developer.sepay.vn/vi/sepay-webhooks/tich-hop-webhook).
- FE thay `PaymentModal.tsx` đang vẽ QR giả và nút tự xác nhận bằng ảnh QR thật, hướng dẫn nội dung chuyển khoản, hạn từ BE và trạng thái “Đang chờ tiền”; socket nhận kết quả, mất socket thì gọi `payment-status`. Cron đối soát qua API giao dịch SePay theo khoảng thời gian, có phân trang và giới hạn tốc độ. [Đối soát giao dịch](https://developer.sepay.vn/vi/sepay-webhooks/doi-soat-giao-dich).

### F.4. Kiểm thử và triển khai

- Thử sandbox/Test mode của **đúng sản phẩm đã chọn** trước khi dùng tiền thật. Với B, SePay có Test mode tách biệt, tạo ngân hàng/webhook giả lập và mô phỏng giao dịch; với A, dùng sandbox merchant và IPN. Tách toàn bộ secret, URL và dữ liệu test/live. [Test mode Webhooks](https://developer.sepay.vn/vi/sepay-webhooks/test-mode/bat-dau-nhanh), [bắt đầu với Cổng thanh toán](https://developer.sepay.vn/vi/cong-thanh-toan/bat-dau).
- Kiểm thử: đúng tiền, sai/thiếu/thừa tiền, mã sai, callback trùng và sai chữ ký, callback đến sau hết hạn, SePay gửi lại, BE restart, socket mất, hai giao dịch cùng mã, sinh viên đóng tab rồi quay lại, thanh toán và scheduler chạy đồng thời, đơn đã nhả giường. Sau đó kiểm tra đối soát và biên lai trong DB.
- Trước go-live: vô hiệu hóa hoặc bỏ đường `POST /student/registrations/{id}/payment` đang cho sinh viên tự xác nhận; kiểm tra cả `BillService.pay()` nếu muốn dùng SePay cho **mọi** hóa đơn, vì hóa đơn hiện cũng đang được đánh dấu PAID khi sinh viên gọi POST. Chỉ route IPN/webhook đã xác thực hoặc luồng thu tiền của nhân viên được phép chốt tiền.

---

## Kế hoạch cũ để đối chiếu (không dùng các đoạn về tạo nháp)

# BẢN ĐẶC TẢ NGHIỆP VỤ & KẾ HOẠCH TRIỂN KHAI CHUẨN XÁC:

# LUỒNG CẤU HÌNH ĐỢT ĐĂNG KÝ KTX (TỰ ĐỘNG HÓA - KHÔNG XÉT DUYỆT)

> **Dự án**: Smart Dormitory Management System (SDMS)  
> **Màn hình**: Cấu hình đợt đăng ký KTX (`/management/registration-campaigns`)  
> **Cốt lõi luồng**:
>
> 1. Quản lý tạo đợt (Thời gian, chỉ tiêu, cấu hình thanh toán, thời gian nhận phòng).
> 2. Đến giờ mở đợt thì sinh viên đăng ký giữ chỗ (Hệ thống tự động ghi nhận, **KHÔNG CẦN DUYỆT THỦ CÔNG**).
> 3. Cấu hình thanh toán linh hoạt: **Thanh toán ngay** HOẶC **Thanh toán sau X giờ** HOẶC **Hạn chót thanh toán riêng**.
> 4. Thanh toán xong ➔ Đến khung thời gian nhận phòng làm thủ tục nhận chìa khóa.

---

## 1. TỔNG QUAN LUỒNG NGHIỆP VỤ TỰ ĐỘNG (END-TO-END FLOW)

```
┌──────────────────────────────────────────────────────────────────────────────────┐
│  BƯỚC 1: QUẢN LÝ THIẾT LẬP ĐỢT ĐĂNG KÝ                                           │
│  - Tên đợt, Năm học, Học kỳ, Tổng chỉ tiêu chỗ (quota).                          │
│  - Thời gian mở / đóng đăng ký: [registrationStart] ──► [registrationEnd]        │
│  - Cấu hình hình thức thanh toán (3 tùy chọn):                                   │
│      + Tùy chọn A: Thanh toán ngay (trong vòng 15 - 30 phút giữ chỗ).            │
│      + Tùy chọn B: Thanh toán sau X giờ (ví dụ: trong vòng 24h, 48h, 72h).       │
│      + Tùy chọn C: Khung thời gian thanh toán riêng (ví dụ: chốt lúc 22/08).     │
│  - Thời gian sinh viên đến nhận phòng: [checkInStart] ──► [checkInEnd]           │
│  - Thời gian lưu trú theo hợp đồng: [stayStart] ──► [stayEnd]                    │
└────────────────────────────────────────┬─────────────────────────────────────────┘
                                         │
                                         ▼
┌──────────────────────────────────────────────────────────────────────────────────┐
│  BƯỚC 2: SINH VIÊN ĐĂNG KÝ (TỰ ĐỘNG 100% - KHÔNG XÉT DUYỆT)                      │
│  - Đến giờ mở đợt (registrationStart): Cổng đăng ký tự động mở.                  │
│  - Sinh viên vào xem sơ đồ: Tòa ➔ Tầng ➔ Phòng ➔ Giường còn trống.               │
│  - Sinh viên chọn giường và ấn "Xác nhận đăng ký":                              │
│      + Hệ thống khóa giữ giường (status = RESERVED).                             │
│      + Giảm 1 chỉ tiêu còn trống của đợt.                                        │
│      + Sinh mã đơn đăng ký (status = PENDING_PAYMENT).                           │
│      + Tính hạn chót thanh toán (paymentDeadline) theo cấu hình của Quản lý.     │
└────────────────────────────────────────┬─────────────────────────────────────────┘
                                         │
                                         ▼
┌──────────────────────────────────────────────────────────────────────────────────┐
│  BƯỚC 3: XỬ LÝ THANH TOÁN & THU HỒI TỰ ĐỘNG                                     │
│  - TRƯỜNG HỢP 1: Sinh viên thanh toán đúng hạn (Online MoMo / VNPAY / Ngân hàng):│
│      + Đơn chuyển sang: CONFIRMED (Đã thanh toán).                               │
│      + Giường chính thức thuộc về SV (status = OCCUPIED).                        │
│      + Sinh viên nhận biên lai và phiếu hẹn nhận phòng.                          │
│                                                                                  │
│  - TRƯỜNG HỢP 2: Quá hạn thanh toán mà sinh viên không nộp tiền (Auto-Reclaim):  │
│      + Hệ thống tự động hủy đơn (status = EXPIRED).                              │
│      + Nhả giường về trống (status = AVAILABLE).                                 │
│      + Hoàn trả lại +1 chỉ tiêu cho đợt để sinh viên khác tiếp tục đăng ký.      │
└────────────────────────────────────────┬─────────────────────────────────────────┘
                                         │
                                         ▼
┌──────────────────────────────────────────────────────────────────────────────────┐
│  BƯỚC 4: THỜI GIAN TIẾP NHẬN PHÒNG (CHECK-IN)                                    │
│  - Đến khung ngày nhận phòng [checkInStart ──► checkInEnd]:                      │
│  - Sinh viên mang CCCD/Thẻ SV đến KTX gặp cán bộ quản lý tòa.                    │
│  - Cán bộ mở hệ thống đối chiếu đơn đã CONFIRMED ➔ Kiểm kê bàn giao chìa khóa.   │
│  - Bấm "Hoàn tất nhận phòng" ➔ Kích hoạt thẻ từ/vân tay ra vào cửa KTX.         │
└──────────────────────────────────────────────────────────────────────────────────┘
```

---

## 2. CHI TIẾT 3 CHẾ ĐỘ CẤU HÌNH THANH TOÁN (PAYMENT CONFIGURATION)

Khi Quản lý tạo hoặc chỉnh sửa đợt đăng ký, hệ thống cung cấp Dropdown chọn **Hình thức thanh toán (`paymentType`)**:

```
+--------------------------------------------------------------------------------------------------+
|  Hình thức thanh toán:                                                                           |
|  (o) 1. Thanh toán ngay (Immediate)                                                              |
|         Sinh viên phải hoàn tất thanh toán online trong vòng [ 30 ] phút để giữ chỗ.             |
|                                                                                                  |
|  ( ) 2. Thanh toán sau X giờ (Hours after booking)                                               |
|         Sinh viên được giữ chỗ và có tối đa [ 48 ] giờ để hoàn tất nộp tiền.                     |
|                                                                                                  |
|  ( ) 3. Khung thời gian thanh toán riêng (Specific Deadline)                                     |
|         Hạn chót thanh toán cố định cho toàn bộ đợt: [ 23:59 22/08/2026 📅 ]                      |
+--------------------------------------------------------------------------------------------------+
```

### Bảng đặc tả kỹ thuật 3 chế độ:

| Chế độ                    | Mã Enum BE            | Ý nghĩa nghiệp vụ                                                                                                           | Cách tính `paymentDeadline` khi SV bấm nộp đơn |
| ------------------------- | --------------------- | --------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------- |
| **Thanh toán ngay**       | `IMMEDIATE`           | Dành cho đợt đăng ký trực tuyến thanh toán tức thì qua cổng VNPAY/MoMo. Hết 15 - 30 phút không nộp tiền là nhả giường ngay. | `now() + 30 phút`                              |
| **Thanh toán sau X giờ**  | `HOURS_AFTER_BOOKING` | Cho sinh viên thời gian (ví dụ: 24h hoặc 48h) để ra ngân hàng nộp hoặc nạp tiền vào tài khoản.                              | `now() + X giờ` (X do quản lý nhập)            |
| **Khung thời gian riêng** | `SPECIFIC_DEADLINE`   | Cho phép cả đợt đăng ký từ ngày A đến ngày B, sau đó có 1 ngày cố định C làm hạn chót nộp tiền dứt điểm.                    | Bằng chính ngày giờ `paymentDeadline` của đợt  |

---

## 3. CƠ CHẾ THỜI GIAN NHẬN PHÒNG (CHECK-IN PERIOD)

Quản lý cấu hình 2 mốc thời gian:

- **`checkInStart` (Bắt đầu đón tiếp)**: Ngày giờ mở cửa tiếp nhận sinh viên vào ở và bàn giao chìa khóa (ví dụ: `07:30 25/08/2026`).
- **`checkInEnd` (Kết thúc đón tiếp)**: Hạn chót sinh viên phải có mặt nhận phòng (ví dụ: `17:00 05/09/2026`).

### Trải nghiệm thực tế của Sinh viên & Quản lý:

1. **Sau khi thanh toán thành công**:
   - Sinh viên nhận thông báo: _"Bạn đã giữ chỗ thành công! Vui lòng đến KTX làm thủ tục nhận phòng từ ngày **25/08/2026** đến trước 17:00 ngày **05/09/2026**."_
   - Sinh viên có thể chọn ngày dự kiến đến nhận phòng (`expectedCheckInDate`) trong khung này.
2. **Tại bàn tiếp đón KTX**:
   - Sinh viên xuất trình mã đăng ký hoặc CCCD.
   - Cán bộ tòa kiểm tra: Đơn đã `CONFIRMED` ➔ Bàn giao chìa khóa ➔ Bấm xác nhận nhận phòng.
3. **Quản lý chỗ trống nếu sinh viên không đến (No-show)**:
   - Nếu quá `checkInEnd` mà sinh viên chưa đến nhận phòng và không liên hệ xin hoãn, BQL có quyền hủy đơn để nhả phòng cho sinh viên đợt bổ sung.

---

## 4. CẬP NHẬT CƠ SỞ DỮ LIỆU (DATABASE SCHEMA)

### 4.1. Bảng `registration_campaigns`

```sql
CREATE TABLE registration_campaigns (
    id VARCHAR(36) PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,                    -- Mã đợt (DK2601)
    name VARCHAR(255) NOT NULL,                          -- Tên đợt (Đăng ký KTX Học kỳ 1 2026-2027)
    academic_year VARCHAR(20) NOT NULL,                  -- 2026 - 2027
    semester VARCHAR(20) NOT NULL,                       -- SEMESTER_1, SEMESTER_2, SUMMER

    -- 1. THỜI GIAN TIẾP NHẬN ĐĂNG KÝ
    registration_start TIMESTAMP WITH TIME ZONE NOT NULL,-- Ngày giờ mở cổng nộp đơn
    registration_end TIMESTAMP WITH TIME ZONE NOT NULL,  -- Ngày giờ đóng cổng nộp đơn

    -- 2. CẤU HÌNH THANH TOÁN (3 CHẾ ĐỘ)
    payment_mode VARCHAR(30) NOT NULL DEFAULT 'HOURS_AFTER_BOOKING',
    -- 'IMMEDIATE', 'HOURS_AFTER_BOOKING', 'SPECIFIC_DEADLINE'
    payment_window_hours INT,                            -- Số giờ thanh toán (dùng khi payment_mode = 'HOURS_AFTER_BOOKING' hoặc 'IMMEDIATE')
    payment_deadline TIMESTAMP WITH TIME ZONE,           -- Hạn chót thanh toán (dùng khi payment_mode = 'SPECIFIC_DEADLINE')

    -- 3. THỜI GIAN NHẬN PHÒNG (CHECK-IN)
    check_in_start TIMESTAMP WITH TIME ZONE NOT NULL,    -- Ngày giờ bắt đầu đón tiếp nhận phòng
    check_in_end TIMESTAMP WITH TIME ZONE NOT NULL,      -- Hạn chót nhận phòng
    check_in_instructions TEXT,                          -- Giấy tờ, đồ dùng cần mang khi nhận phòng

    -- 4. THỜI GIAN LƯU TRÚ HỢP ĐỒNG (TÍNH TIỀN)
    stay_start DATE NOT NULL,                            -- Bắt đầu kỳ ở
    stay_end DATE NOT NULL,                              -- Kết thúc kỳ ở

    -- 5. CHỈ TIÊU & THỐNG KÊ
    total_quota INT NOT NULL DEFAULT 0,                  -- Tổng số chỗ mở đợt này
    registered_count INT NOT NULL DEFAULT 0,             -- Số chỗ đang được giữ (chờ thanh toán + đã thanh toán)
    confirmed_count INT NOT NULL DEFAULT 0,              -- Số chỗ đã nộp tiền thành công
    checked_in_count INT NOT NULL DEFAULT 0,             -- Số sinh viên đã nhận phòng thực tế

    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',         -- DRAFT, UPCOMING, OPEN, CLOSED, CANCELLED
    description TEXT,
    created_by VARCHAR(100),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_camp_status ON registration_campaigns(status);
CREATE INDEX idx_camp_reg_time ON registration_campaigns(registration_start, registration_end);
```

### 4.2. Bảng `registrations` (Cập nhật liên kết)

```sql
ALTER TABLE registrations
ADD COLUMN campaign_id VARCHAR(36) REFERENCES registration_campaigns(id) ON DELETE SET NULL;
```

---

## 5. MÔ HÌNH HÓA TRONG BACKEND (SPRING BOOT 4 / JAVA 21)

### 5.1. Enum cấu hình thanh toán

```java
package fit.se.smartdormitorymanagementsystemserver.enums;

public enum PaymentMode {
    IMMEDIATE,            // Thanh toán ngay trong 15-30 phút
    HOURS_AFTER_BOOKING,  // Thanh toán sau X giờ (24h, 48h, 72h)
    SPECIFIC_DEADLINE     // Hạn chót thanh toán riêng cho toàn đợt
}
```

### 5.2. Logic tính hạn thanh toán tự động khi sinh viên đăng ký (`RegistrationService.java`)

```java
// Khi sinh viên bấm đăng ký giường:
OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
OffsetDateTime paymentDeadline;

switch (campaign.getPaymentMode()) {
    case IMMEDIATE ->
        paymentDeadline = now.plusMinutes(campaign.getPaymentWindowHours() != null ? campaign.getPaymentWindowHours() : 30);
    case HOURS_AFTER_BOOKING ->
        paymentDeadline = now.plusHours(campaign.getPaymentWindowHours() != null ? campaign.getPaymentWindowHours() : 48);
    case SPECIFIC_DEADLINE ->
        paymentDeadline = campaign.getPaymentDeadline();
    default ->
        paymentDeadline = now.plusHours(48);
}

registration.setPaymentDeadline(paymentDeadline);
registration.setStatus(RegistrationStatus.PENDING_PAYMENT); // Giữ chỗ, chờ thanh toán
```

### 5.3. Tiến trình tự động thu hồi giường quá hạn thanh toán (`RegistrationReclaimScheduler.java`)

Không cần người duyệt, hệ thống chạy tự động mỗi phút:

```java
@Scheduled(cron = "0 */1 * * * *")
@Transactional
public void reclaimExpiredReservations() {
    OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

    // Tìm các đơn PENDING_PAYMENT đã quá hạn thanh toán
    List<Registration> expiredList = registrationRepository.findExpiredReservations(now);

    for (Registration reg : expiredList) {
        // 1. Hủy đơn
        reg.setStatus(RegistrationStatus.CANCELLED);
        reg.setProcessedNote("Hệ thống tự động hủy do quá hạn thanh toán");
        registrationRepository.save(reg);

        // 2. Nhả giường về AVAILABLE
        Bed bed = reg.getBed();
        bed.setStatus(BedStatus.AVAILABLE);
        bed.setStudentId(null);
        bedRepository.save(bed);

        // 3. Hoàn trả chỉ tiêu cho đợt
        if (reg.getCampaign() != null) {
            campaignRepository.decrementRegisteredCount(reg.getCampaign().getId());
        }
    }
}
```

---

## 6. GIAO DIỆN FORM CẤU HÌNH ĐỢT ĐĂNG KÝ (FRONTEND MODAL)

Giao diện form tạo đợt đăng ký mới trên màn hình quản trị viên sẽ có đầy đủ các mục trực quan:

```
+--------------------------------------------------------------------------------------------------+
|  TẠO ĐỢT ĐĂNG KÝ KÝ TÚC XÁ MỚI                                                               [X] |
+--------------------------------------------------------------------------------------------------+
| 1. Thông tin chung:                                                                              |
|    Tên đợt: [ Đăng ký KTX Học kỳ 1 Năm học 2026 - 2027                                     ]     |
|    Năm học: [ 2026 - 2027 v ]          Học kỳ: [ Học kỳ 1 v ]                                    |
|    Tổng chỉ tiêu mở (chỗ ở): [ 1.500 ]                                                           |
|                                                                                                  |
| 2. Thời gian tiếp nhận đăng ký:                                                                  |
|    - Mở cổng đăng ký:    [ 08:00 01/08/2026 📅 ]                                                 |
|    - Đóng cổng đăng ký:  [ 23:59 20/08/2026 📅 ]                                                 |
|                                                                                                  |
| 3. Cấu hình thời hạn thanh toán:                                                                 |
|    Hình thức thanh toán:                                                                         |
|    ( ) Thanh toán ngay (trong vòng [ 30 ] phút sau khi chọn giường)                              |
|    (o) Cho phép thanh toán sau [ 48 ] giờ kể từ khi chọn giường                                  |
|    ( ) Đặt hạn chót thanh toán cố định: [ 23:59 22/08/2026 📅 ]                                   |
|                                                                                                  |
| 4. Thời gian tiếp nhận phòng (Check-in) & Hợp đồng lưu trú:                                      |
|    - Bắt đầu đón nhận phòng: [ 07:30 25/08/2026 📅 ]                                             |
|    - Hạn chót nhận phòng:    [ 17:00 05/09/2026 📅 ]                                             |
|    - Thời gian lưu trú HĐ:   [ 01/09/2026 📅 ]  đến  [ 31/01/2027 📅 ]                            |
|    - Hướng dẫn nhận phòng:                                                                       |
|      [ Sinh viên mang CCCD gốc, thẻ sinh viên khi đến bàn quản lý tòa để nhận chìa khóa.   ]     |
+--------------------------------------------------------------------------------------------------+
|                                                                [ Hủy bỏ ]   [ Lưu & Công bố ]    |
+--------------------------------------------------------------------------------------------------+
```

---

## 7. CÁC BƯỚC THỰC THI (ACTION PLAN)

| Bước  | Module                 | Nhiệm vụ cụ thể                                                                                                                                                |
| ----- | ---------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **1** | **Backend DB & Model** | Tạo entity `RegistrationCampaign`, enum `PaymentMode`, `CampaignStatus`. Thêm `campaign_id` vào `registrations`. Chạy script tạo bảng Postgres.                |
| **2** | **Backend Service**    | Viết `RegistrationCampaignService`: CRUD đợt, tính toán thời gian `paymentDeadline` theo 3 chế độ khi sinh viên đăng ký, atomic increment/decrement chỉ tiêu.  |
| **3** | **Backend Cron**       | Viết `RegistrationCampaignScheduler` (đổi trạng thái `UPCOMING` ➔ `OPEN` ➔ `CLOSED`) & `RegistrationReclaimScheduler` (tự động nhả giường quá hạn thanh toán). |
| **4** | **Backend Controller** | Viết Controller `/management/registration-campaigns` cho Quản lý và `/student/registration-campaigns/active` cho Sinh viên.                                    |
| **5** | **Frontend Service**   | Tạo `registration-campaign.api.ts` kết nối REST API.                                                                                                           |
| **6** | **Frontend Quản lý**   | Cập nhật `RegistrationCampaignsPage.tsx`: Form tạo đợt có 3 chế độ thanh toán, mốc nhận phòng, danh sách bảng thật, bộ lọc.                                    |
| **7** | **Frontend Sinh viên** | Trang `/student/register-dorm` đọc thông tin đợt active, hiển thị đồng hồ đếm ngược nộp đơn và hạn chót thanh toán.                                            |
| **8** | **Kiểm thử**           | Chạy `./mvnw.cmd test` và `npm run build`, kiểm tra kịch bản giữ chỗ và tự động nhả chỗ khi quá hạn thanh toán.                                                |
