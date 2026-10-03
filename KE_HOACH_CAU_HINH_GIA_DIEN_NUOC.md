# KẾ HOẠCH CẤU HÌNH GIÁ ĐIỆN, NƯỚC — Smart Dormitory Management System

*Phạm vi: BQL cấu hình giá điện/nước áp dụng cho toàn bộ KTX; backend dùng cấu hình đó để tính **chi phí tham khảo** trên các màn hình điện nước hiện có của BQL và sinh viên. Theo cách phân tích của `KE_HOACH_HOAN_THIEN_LUONG_THONG_BAO.md`, phần hiện trạng có bằng chứng `file:line`, phần đề xuất và điểm chưa xác minh được tách riêng. Nội dung dưới đây là đặc tả ban đầu; phần triển khai đã được ghi ở mục ngay sau đây.*

## TRẠNG THÁI TRIỂN KHAI

- Đã thêm hai entity/bảng `utility_tariff_version`, `utility_tariff_tier` và script PostgreSQL `src/main/resources/database/utility_tariff_schema.sql`. Môi trường phát triển dùng `ddl-auto=update`; khi triển khai môi trường dùng `validate`, chạy script SQL trước.
- Đã thêm đủ năm API cấu hình bằng `POST` và body JSON, quyền xem/quản lý riêng, audit thao tác, phiên bản giá và kiểm tra bậc thêm/xóa. DTO được gộp trong `TariffDtos.java`; tier dùng quan hệ JPA, không cần repository riêng hay enum file riêng.
- Đã nối giá toàn KTX vào ba API điện nước hiện có của BQL/SV. Giá có hiệu lực giữa tháng hoặc thiếu số đo thì chi phí tham khảo để `null`; giá lịch sử nêu trong tài liệu không được tự kích hoạt. Không nối API lập hóa đơn.
- Đã thêm trang cấu hình BQL, điều hướng, type, i18n Việt/Anh và bỏ phép tính tiền hardcode ở FE/IoT. FE hiển thị chi phí tham khảo theo phòng/tháng, không gọi đó là khoản phải thu.

## 0. CHỐT PHẠM VI TRIỂN KHAI

| Hạng mục | Chốt thực hiện trong lần này |
|---|---|
| Bảng PostgreSQL mới | **2 bảng**: `utility_tariff_version` (phiên bản giá điện/nước toàn KTX) và `utility_tariff_tier` (danh sách bậc linh hoạt, có thể thêm/xóa trong bản nháp). Không thêm bảng hóa đơn. |
| API | **8 API POST cần tạo/sửa**: 5 API cấu hình giá mới và 3 API điện nước hiện có được sửa response/cách tính. `POST /management/utilities/analytics` vẫn chạy như hiện tại, không cần sửa vì chỉ thống kê sản lượng. Từng request body ở D.2. Không thêm API lập hóa đơn. |
| Màn hình mới | **1 trang BQL** `Cấu hình giá điện nước`, gồm form Điện/Nước, thêm/xóa bậc, xem trước, kích hoạt và lịch sử phiên bản. |
| Màn hình hiện có cần cập nhật | Trang điện nước BQL và trang điện nước SV dùng chi phí ước tính do server tính theo giá toàn KTX; bỏ số tiền tính từ giá hardcode. |

**8 API POST cần tạo/sửa:**

| Tạo mới (5) | Sửa API hiện có (3) |
|---|---|
| `POST /management/utility-tariffs/search` | `POST /management/utilities/rooms` |
| `POST /management/utility-tariffs/create` | `POST /management/utilities/summary` |
| `POST /management/utility-tariffs/update` | `POST /student/utilities` |
| `POST /management/utility-tariffs/preview` | — |
| `POST /management/utility-tariffs/activate` | — |

**Tạo mới — server** (đường dẫn gốc `src/main/java/fit/se/smartdormitorymanagementsystemserver/`):

- `models/UtilityTariffVersion.java`, `models/UtilityTariffTier.java`; `repository/UtilityTariffVersionRepository.java`, `repository/UtilityTariffTierRepository.java`.
- `enums/UtilityCommodity.java`, `enums/UtilityPricingMode.java`, `enums/UtilityTariffStatus.java`.
- `service/UtilityTariffService.java` (quản lý phiên bản) và `service/UtilityPricingService.java` (một hàm tính giá dùng chung); `controller/UtilityTariffController.java`.
- `dto/utilitytariff/` gồm `TariffSearchRequest.java`, `TariffCreateRequest.java`, `TariffUpdateRequest.java`, `TariffPreviewRequest.java`, `TariffActivateRequest.java`, `TariffResponse.java`, `TariffTierResponse.java`, `TariffPreviewResponse.java`. Tạo migration SQL cho đúng **2 bảng** và ràng buộc hiệu lực; tên file migration theo cơ chế được chọn khi triển khai (repo hiện dùng `ddl-auto=update`).

**Tạo mới — web** (đường dẫn gốc `src/`):

- `features/utility-tariff/pages/UtilityTariffConfigPage.tsx`, `features/utility-tariff/components/TariffTierEditor.tsx`, `features/utility-tariff/api/utility-tariff.api.ts`, `features/utility-tariff/validation/utility-tariff.validation.ts`, `features/utility-tariff/index.ts`.
- `common/types/utility-tariff.type.ts`. Các thành phần form/preview riêng khác tách vào `features/utility-tariff/components/` theo `PROJECT_RULES.md` khi triển khai.

**Sửa file hiện có:**

| Repo | File | Sửa để làm gì |
|---|---|---|
| Server | `controller/UtilityManagementController.java`, `service/UtilityTelemetryClient.java` | Giữ 3 API POST BQL, nhận số đo IoT rồi trả chi phí ước tính tính bằng cấu hình server thay vì proxy số tiền IoT. |
| Server | `service/StudentUtilitiesService.java`, `controller/StudentUtilitiesController.java` | Giữ POST SV; bổ sung response chi phí tham khảo của phòng và trạng thái thiếu giá/dữ liệu. |
| Server | `security/PermissionCodes.java`, `security/PermissionCatalog.java`, `config/PermissionDataInitializer.java` | Thêm quyền xem/quản lý cấu hình giá toàn KTX. |
| IoT | `service/TelemetryService.java`, `controller/TelemetryController.java`, `dto/UtilityRoomItemDto.java`, `dto/UtilitySummaryDto.java` | Ngừng coi hằng 3.000/15.000 và các `cost` IoT là nguồn tiền hiển thị; API IoT cung cấp sản lượng/trạng thái dữ liệu. Giữ endpoint POST đang dùng. |
| Web | `app/router/route.constants.ts`, `app/router/routes.tsx`, `app/router/navigation.config.ts`, `app/i18n/locales/vi.ts`, `app/i18n/locales/en.ts`, `common/constants/permissions.ts`, `common/types/index.ts` | Đăng ký trang BQL, menu, quyền và bản dịch theo `PROJECT_RULES.md`. |
| Web | `features/utility-management/api/utility.api.ts`, `pages/UtilityManagementPage.tsx`, `components/UtilityRoomTable.tsx`, `components/UtilityManagementSummary.tsx`, `common/types/utility-management.type.ts` | Đọc chi phí ước tính và trạng thái mới, không hiển thị `0 đ` khi chưa có giá. |
| Web | `features/student-utilities/api/student-utilities.api.ts`, `pages/StudentUtilitiesPage.tsx`, `utils/usage.ts`, `components/UtilityDailyDetail.tsx`, `components/ConsumptionHistoryCard.tsx`, `components/UtilityMonthlyOverview.tsx`, `components/UtilitySummaryCards.tsx`, `common/types/student-utilities.type.ts` | Bỏ phép nhân giá theo ngày, hiển thị sản lượng/ngày và tổng chi phí tham khảo tháng do server tính. |

**Danh sách file là dự kiến theo cấu trúc repo đang có.** Không sửa `Bill.java`, `BillService.java`, API thanh toán, trang công nợ hay `UtilityReportPage.tsx` trong lần này.

**Ranh giới:** Giai đoạn này **không lập, chốt, phát hành hoặc thanh toán hóa đơn điện nước**; không sửa `Bill`, `BillType`, `BillService` hay quy trình cấn trừ. Không thêm bảng công tơ, kỳ hóa đơn, bảng phân bổ, adjustment hay báo cáo công nợ. Số tiền điện nước hiển thị là **ước tính theo dữ liệu IoT và cấu hình giá**, không phải khoản phải thu của sinh viên. Phần hóa đơn sẽ có kế hoạch riêng sau.

---

## A. KẾT LUẬN NGHIỆP VỤ VÀ LUỒNG MỤC TIÊU

**Phạm vi giá:** BQL có **một bộ giá điện và một bộ giá nước có hiệu lực tại mỗi thời điểm cho toàn bộ KTX**. Không cấu hình theo tòa, tầng, phòng, công tơ hay sinh viên. Các tòa/phòng vẫn có sản lượng khác nhau nhưng dùng cùng phiên bản giá tương ứng loại điện/nước.

**Điện:** Bảng người dùng đưa là sáu bậc sinh hoạt 1.728 / 1.786 / 2.074 / 2.612 / 2.919 / 3.015 đ/kWh. Đây là **giá lịch sử năm 2023**, dùng để mô tả giao diện và kiểm thử công thức, không tự kích hoạt cho năm 2026. Ký túc xá thuộc trường hợp điện sinh hoạt; quy tắc định mức theo số người cư trú và trường hợp không kê khai được số người cần đối chiếu hợp đồng điện thực tế trước khi dùng số ước tính cho mục đích thu tiền. Nguồn: [Thông tư 60/2025/TT-BCT, Điều 12](https://vbpl.vn/TW/Pages/vbpq-toanvan.aspx?ItemID=184102), [EVN — biểu giá năm 2023](https://evn.com.vn/userfile/User/tcdl/files/Quy%20dinh%20gia%20ban%20dien%202023%20-%20new.pdf), [Bộ Công Thương — điều chỉnh giá năm 2025](https://moit.gov.vn/tin-tuc/phat-trien-nang-luong/dieu-chinh-gia-ban-le-dien-binh-quan-tu-ngay-10-5-2025.html).

**Nước:** Chưa có địa phương, nhà cung cấp hay giá nước cụ thể. BQL nhập một đơn giá đ/m³ phù hợp; không lấy hằng 15.000 đ/m³ trong IoT làm mặc định chính thức. Chỉ thêm chế độ nước nhiều bậc khi hợp đồng thực tế yêu cầu. Nguồn khung giá: [Thông tư 44/2021/TT-BTC](https://vbpl.vn/nganhangnhanuoc/Pages/ivbpq-thuoctinh.aspx?ItemID=151033&Keyword=).

```text
BQL tạo/sửa bản nháp → xem trước → kích hoạt bộ giá toàn KTX (PostgreSQL)
                                                ↓
IoT cung cấp sản lượng kWh, m³ → server chọn giá hiệu lực → tính chi phí ước tính
                                                ↓
                             Màn BQL + màn SV hiển thị cùng kết quả
```

**Nguồn sự thật:** PostgreSQL giữ phiên bản giá và một dịch vụ tính giá ở backend nghiệp vụ. IoT tiếp tục giữ số đo; FE chỉ hiển thị kết quả backend. Không nhân đơn giá trong FE hoặc tiếp tục lấy hằng giá IoT làm chi phí hệ thống. Khi chưa có giá hiệu lực hoặc số đo hợp lệ, trả `estimatedCost: null` kèm lý do; không hiển thị `0 đ` như thể miễn phí.

---

## B. KIỂM TOÁN HIỆN TRẠNG

| # | Thành phần | Bằng chứng | Hiện trạng / việc cần làm |
|---|---|---|---|
| B1 | API BQL điện nước | Server `controller/UtilityManagementController.java:17-70` | Các POST `summary`, `analytics`, `rooms` chỉ proxy JSON từ IoT; chưa đọc cấu hình giá. |
| B2 | Giá trong IoT | IoT `service/TelemetryService.java:36-37,466,611-613` | Giá điện 3.000 đ/kWh, nước 15.000 đ/m³ hardcode và nhân tuyến tính bằng `double`. Đây là nguồn số tiền BQL đang thấy. |
| B3 | Dữ liệu điện nước SV | IoT `controller/TelemetryController.java:83-103`; server `service/StudentUtilitiesService.java:33-48` | POST trả số đọc tháng của phòng hiện tại cùng hai đơn giá hardcode; chưa có chi phí tính theo cấu hình server. |
| B4 | Tính tiền ở FE SV | `features/student-utilities/utils/usage.ts:80-93` | FE nhân mỗi ngày với đơn giá một mức rồi cộng; sai khi điện tính lũy tiến cho tổng tháng. |
| B5 | Trang BQL | `features/utility-management/pages/UtilityManagementPage.tsx:28-56`, `features/utility-management/api/utility.api.ts` | Có danh sách phòng/tổng hợp; chưa có màn hình cấu hình giá. |
| B6 | Quyền | Server `security/PermissionCodes.java`, `controller/UtilityManagementController.java:18` | `iot.xem` chỉ nên xem dữ liệu; cần quyền riêng cho xem/sửa cấu hình giá. |
| B7 | API lập hóa đơn | `controller/UtilityManagementController.java:71-80` | `/management/utilities/bills/generate` trả HTTP 501. **Giữ ngoài phạm vi**, không nối endpoint này trong plan hiện tại. |
| B8 | Báo cáo tiện ích | FE `features/reports/pages/UtilityReportPage.tsx:32-35` | `reportRows=[]`; báo cáo công nợ không thuộc lần triển khai cấu hình giá. |
| B9 | Dữ liệu mô phỏng | IoT `models/HourlyTelemetryDocument.java:44`, `service/TelemetryService.java:164` | Có `REAL`/`SIMULATED`; nếu UI hiển thị chi phí từ dữ liệu mô phỏng, phải gắn nhãn rõ là ước tính/demo. |
| B10 | CSDL server | `src/main/resources/application.properties:12` | `ddl-auto=update`; thêm bảng giá cần migration có kiểm soát khi triển khai. |

---

## C. QUY TẮC CẤU HÌNH VÀ TÍNH CHI PHÍ THAM KHẢO

### C.1. Phiên bản giá toàn KTX

Một phiên bản gồm `id`, `commodity` (`ELECTRICITY`/`WATER`), `pricingMode` (`PROGRESSIVE`/`FLAT_PER_UNIT`), các bậc hoặc đơn giá, `effectiveFrom`, `effectiveTo` (exclusive), `status` (`DRAFT`, `SCHEDULED`, `ACTIVE`, `SUPERSEDED`), `createdBy`, `createdAt`, `activatedBy`, `activatedAt`, `version`. Không có `scope`, `buildingId`, `roomId`, `meterId` trong cấu hình giá hay request tạo/sửa giá.

Ràng buộc: mỗi loại chỉ có **một giá hiệu lực tại một thời điểm trên toàn KTX**; các khoảng hiệu lực của cùng loại không chồng nhau; không sửa phiên bản đã kích hoạt mà tạo phiên bản mới. **Số bậc do BQL quyết định, không cố định sáu bậc**: có thể thêm hoặc xóa bậc khi bộ giá còn là bản nháp, nhưng phải còn ít nhất một bậc. Sau mỗi lần chỉnh, các ngưỡng phải bắt đầu từ 0, tăng liên tục, không chồng/gãy khoảng; chỉ bậc cuối được có `upperExclusive: null`; đơn giá không âm. Giá lưu `BigDecimal`; tiền hiển thị làm tròn VND nhất quán ở backend. Khi đổi giá giữa tháng, tiền tham khảo chia sản lượng theo ngày/interval có giá tương ứng; nếu dữ liệu không đủ để chia chính xác, trả trạng thái `INSUFFICIENT_DATA` thay vì áp tùy tiện một giá cho cả tháng.

**Sáu bậc điện do người dùng cung cấp — ví dụ kiểm thử, không phải số bậc bắt buộc:**

| Bậc | Khoảng kWh/tháng của một định mức | Giá (đ/kWh) |
|---|---:|---:|
| 1 | 0–50 | 1.728 |
| 2 | Trên 50–100 | 1.786 |
| 3 | Trên 100–200 | 2.074 |
| 4 | Trên 200–300 | 2.612 |
| 5 | Trên 300–400 | 2.919 |
| 6 | Trên 400 | 3.015 |

Hàm tính lũy tiến với `Q` kWh: `Σ max(0, min(Q, upper_i) - lower_i) × unitPrice_i`. Ví dụ 250 kWh với một định mức: `50×1.728 + 50×1.786 + 100×2.074 + 50×2.612 = 513.700 đ`. **Không** nhân toàn bộ 250 kWh với giá bậc 4. Nước một giá: `m³ × unitPrice`.

### C.2. Cách áp dụng vào các màn hình hiện có

1. Tại màn BQL, server lấy số kWh/m³ của từng phòng từ IoT, tra phiên bản giá toàn KTX theo thời gian, trả `electricityEstimatedCost`, `waterEstimatedCost`, `tariffVersionId`, `estimateStatus`. Tổng tiền trong `summary` được tính từ cùng kết quả phòng; không dùng `totalCost` hardcode của IoT. Bộ lọc tòa/phòng chỉ lọc **dữ liệu hiển thị**, không chọn biểu giá khác.
2. Tại màn SV, `POST /student/utilities` vẫn nhận tháng trong body. Server lấy số đo qua IoT và trả sản lượng/biểu đồ cùng **chi phí tham khảo của cả tháng** do backend tính. FE bỏ phép nhân giá theo từng ngày ở `usage.ts:80-81`; nếu vẫn hiển thị từng ngày thì chỉ hiển thị kWh/m³, không gắn “tiền ngày” với sáu bậc vì tiền lũy tiến phụ thuộc tổng tháng.
3. Phòng có nhiều SV: trong phạm vi này, số tiền đang xem là **ước tính cho phòng**, không chia thành phần mỗi SV. Hai SV cùng phòng thấy cùng tổng phòng với nhãn rõ “Chi phí ước tính của phòng”. Việc chia tiền cho từng người và định mức theo cư trú để thu tiền sẽ được thiết kế ở giai đoạn hóa đơn sau.
4. Nếu bản ghi là `SIMULATED`, thiếu chỉ số hoặc IoT lỗi, vẫn có thể hiện sản lượng/ước tính khi phù hợp nhưng phải gắn nhãn `Dữ liệu mô phỏng`/`Chưa đủ dữ liệu`; không dùng số này như tiền phải trả. Trang đang xem tháng cũ theo phòng hiện tại là giới hạn hiện có của `StudentUtilitiesService`; giai đoạn này cần ít nhất **không hiển thị chi phí phòng hiện tại như chi phí cá nhân của SV trong tháng cũ**. Việc theo dõi nhiều phòng trong cùng tháng để phân bổ tiền nằm ở plan hóa đơn sau.
5. Backend trả rõ `calculationBasis` (`ROOM_ESTIMATE`), `priceStatus` (`CONFIGURED`/`MISSING`), `dataStatus` (`REAL`/`SIMULATED`/`INSUFFICIENT_DATA`), giá trước thuế/phí và ghi chú về khoản nào chưa tính. Không gọi số tiền này là `finalAmount`, `debt`, `payable` hay trạng thái đã thanh toán.

---

## D. DỮ LIỆU, API POST VÀ GIAO DIỆN

### D.1. PostgreSQL tối thiểu

| Bảng | Trường chính | Ràng buộc |
|---|---|---|
| `utility_tariff_version` | Loại, mode, hiệu lực, trạng thái, người tạo/kích hoạt, timestamps, version | Không chồng khoảng hiệu lực theo **loại**, không có phạm vi tòa/phòng |
| `utility_tariff_tier` | `tariff_id`, `ordinal`, `lower_inclusive`, `upper_exclusive`, `unit_price` | Unique `(tariff_id, ordinal)`; số dòng linh hoạt, tối thiểu 1; liên tục, bậc cuối mở |

Giá nước một mức có thể lưu như **một bậc từ 0 đến vô hạn**, dùng cùng bảng tier để đơn giản hóa hàm tính. Nếu BQL cần thêm bậc cho nước, đổi `pricingMode` sang `PROGRESSIVE` trong bản nháp rồi thêm các khoảng; chế độ `FLAT_PER_UNIT` chỉ nhận một bậc. Không thêm schema Bill, công tơ, kỳ chốt hay bảng phân bổ trong phạm vi này. Audit thao tác BQL dùng `AuditLogService` hiện có.

### D.2. API đề xuất

**Quy ước:** Tất cả API mới và API điện nước cần điều chỉnh đều dùng HTTP **POST** với `Content-Type: application/json`; ID, tháng và bộ lọc ở **request body**. Request không có tham số dùng `{}`. Dùng DTO request/response có validation. `studentId` lấy từ JWT, không nhận trong body từ FE. Response chi phí trả `null` cùng trạng thái nếu thiếu giá/số đo. Mọi phiên bản giá trong API đều ngầm áp dụng cho toàn KTX.

| Method + API | Request body mẫu | Mục đích |
|---|---|---|
| `POST /management/utility-tariffs/search` | `{"commodity":"ELECTRICITY","status":"ACTIVE","at":"2026-10-01","page":0,"size":20}`; không lọc gửi `{}` | Lịch sử và giá đang áp dụng |
| `POST /management/utility-tariffs/create` | `{"commodity":"WATER","pricingMode":"FLAT_PER_UNIT","effectiveFrom":"2026-11-01","tiers":[{"lowerInclusive":0,"upperExclusive":null,"unitPrice":15000}]}` | Tạo nháp; **15.000 chỉ minh họa JSON, FE không điền sẵn** |
| `POST /management/utility-tariffs/update` | `{"tariffId":"T-1","version":1,"tiers":[{"lowerInclusive":0,"upperExclusive":100,"unitPrice":2000},{"lowerInclusive":100,"upperExclusive":null,"unitPrice":2500}]}` | Sửa bản nháp; nếu gửi `tiers`, thay **toàn bộ** danh sách bậc bằng mảng mới để hỗ trợ thêm/xóa, validate lại và chống ghi đè đồng thời |
| `POST /management/utility-tariffs/preview` | `{"tariffId":"T-1","consumption":250,"calculationDate":"2023-05-04"}` | Xem chi tiết bậc và số tiền ước tính, không ghi dữ liệu tiêu thụ |
| `POST /management/utility-tariffs/activate` | `{"tariffId":"T-2","version":1,"effectiveFrom":"2026-11-01"}` | Kích hoạt toàn KTX, chặn chồng hiệu lực, ghi audit |
| `POST /management/utilities/rooms` (hiện có, sửa response) | `{"building":"A","month":10,"year":2026}` | Trả sản lượng IoT và chi phí ước tính backend cho từng phòng |
| `POST /management/utilities/summary` (hiện có, sửa response) | `{"building":"all","month":10,"year":2026}` | Tổng sản lượng/chi phí ước tính từ cùng hàm tính phòng |
| `POST /student/utilities` (hiện có, sửa response) | `{"month":"2026-10"}` | Số đo và chi phí ước tính **của phòng**, kèm nhãn trạng thái/phiên bản giá |

`POST /management/utilities/analytics` với body `{"building":"all","month":10,"year":2026}` tiếp tục thống kê **sản lượng**, không sửa contract và không đưa vào 8 API cần tạo/sửa.

Request tạo điện sáu bậc dùng cùng `POST /management/utility-tariffs/create`:

```json
{
  "commodity": "ELECTRICITY",
  "pricingMode": "PROGRESSIVE",
  "effectiveFrom": "2023-05-04",
  "tiers": [
    { "lowerInclusive": 0, "upperExclusive": 50, "unitPrice": 1728 },
    { "lowerInclusive": 50, "upperExclusive": 100, "unitPrice": 1786 },
    { "lowerInclusive": 100, "upperExclusive": 200, "unitPrice": 2074 },
    { "lowerInclusive": 200, "upperExclusive": 300, "unitPrice": 2612 },
    { "lowerInclusive": 300, "upperExclusive": 400, "unitPrice": 2919 },
    { "lowerInclusive": 400, "upperExclusive": null, "unitPrice": 3015 }
  ]
}
```

Đây là **dữ liệu lịch sử để kiểm thử**, không tự kích hoạt; BQL phải nhập bộ giá có hiệu lực thực tế trước khi áp dụng. **Không** thêm API `periods/lock`, `periods/publish`, `bills/generate` hoặc API thanh toán vào lần này. Endpoint `POST /management/utilities/bills/generate` đang trả 501 giữ nguyên và không hiển thị nút gọi trong màn cấu hình giá.

### D.3. Màn hình web

- Trong nhóm **Quản lý điện nước**, thêm trang **Cấu hình giá điện nước** với nhãn “Áp dụng cho toàn bộ KTX”. Có tab Điện/Nước, danh sách phiên bản, form bậc giá/đơn giá, ngày hiệu lực, xem trước và nút kích hoạt. Form bậc có nút **Thêm bậc** và **Xóa** ở từng dòng; khi thêm, dòng mới đứng trước bậc cuối hoặc trở thành bậc cuối, rồi BQL nhập ngưỡng và đơn giá. Không cho xóa bậc duy nhất; hiển thị lỗi ngay khi ngưỡng bị trùng/gãy hoặc thiếu đơn giá. Chỉ cho chỉnh danh sách bậc của bản nháp; bản đã kích hoạt được xem và tạo phiên bản mới để sửa. Không có bộ chọn phạm vi tòa/phòng/công tơ. Phần giao diện tuân theo `PROJECT_RULES.md`: form tách component trong feature, route constant tập trung, nhãn Việt/Anh, responsive và màu semantic.
- Trang quản lý điện nước hiện có dùng `estimatedCost` từ server và hiện nhãn **Ước tính**; khi thiếu giá/IoT lỗi thì hiển thị trạng thái thay vì `0 đ`. Nhãn dữ liệu mô phỏng hiện cạnh kết quả nếu có.
- Trang SV hiển thị điện/nước tiêu thụ theo ngày và tổng chi phí tham khảo của phòng theo tháng. Bỏ giá/tiền ngày hardcode ở FE; ghi rõ số này **chưa phải hóa đơn hoặc phần tiền mỗi SV phải trả**.
- Không triển khai trang báo cáo hóa đơn điện nước, nút phát hành hoặc luồng thanh toán ở giai đoạn này.

---

## E. THỨ TỰ TRIỂN KHAI

| Bước | Công việc | Kết quả |
|---|---|---|
| 1 | Migration 2 bảng giá, repository/service tính giá, validate bậc, quyền xem/sửa, audit | BQL có thể tạo nháp, xem trước, kích hoạt một giá điện và một giá nước toàn KTX |
| 2 | Màn hình BQL cấu hình giá, FE API POST + body; hiển thị lịch sử và trạng thái | Cấu hình sử dụng được, không có lựa chọn giá theo tòa/phòng |
| 3 | Server đọc số đo IoT, tính chi phí tham khảo bằng cấu hình; sửa response POST BQL/SV; bỏ dùng giá hardcode IoT trong các response hiển thị | Cùng một sản lượng + ngày + biểu giá cho cùng kết quả ở các màn hình |
| 4 | Cập nhật nhãn/empty state ở BQL/SV và kiểm tra regression | Không có tiền hardcode/tiền ngày lũy tiến sai; không phát sinh hóa đơn |

---

## F. KIỂM THỬ VÀ TIÊU CHÍ NGHIỆM THU

- **Công thức và chỉnh bậc:** kiểm thử 0/50/51/100/101/200/250/400/401 kWh; 250 kWh theo bộ giá mẫu = **513.700 đ** trước thuế/phí; nước một mức; tiền `BigDecimal` và cách làm tròn VND. BQL thêm bậc giữa/cuối, xóa bậc giữa/cuối, lưu lại và xem trước đúng theo danh sách mới; mảng rỗng, ngưỡng trùng/gãy, bậc cuối không mở hoặc có nhiều bậc cuối phải bị từ chối. Bản giá đã kích hoạt không thể thêm/xóa bậc trực tiếp.
- **Phiên bản:** hai giá cùng loại không chồng hiệu lực; sửa giá đang áp dụng bằng phiên bản mới; kích hoạt đồng thời không tạo hai giá active; tòa A và B có cùng sản lượng/ngày nhận cùng đơn giá và cách tính.
- **API/quyền:** toàn bộ API trong D.2 là POST với JSON body; BQL có quyền xem nhưng không quản lý không thể kích hoạt; SV không xem dữ liệu phòng người khác; body không cho truyền scope tòa/phòng để đổi giá.
- **Hiển thị:** BQL `rooms` và `summary` cùng tổng chi phí; SV thấy tổng phòng có nhãn “Ước tính”; không có giá active thì chi phí là `null`/“Chưa cấu hình”, không phải 0; dữ liệu mô phỏng có nhãn; đổi giá hiệu lực làm các lần xem sau dùng đúng phiên bản theo ngày.
- **Ranh giới:** không gọi endpoint lập Bill, không có bản ghi `Bill` mới, không đổi luồng thanh toán/cấn trừ hiện tại. Không cần kiểm thử nghiệp vụ hóa đơn trong plan này.

---

## G. ĐIỂM CẦN XÁC MINH KHI TRIỂN KHAI

1. **Biểu giá điện hiện hành** và **giá nước tại địa phương/nhà cung cấp** chưa được cung cấp; sáu mức 1.728–3.015 là dữ liệu lịch sử. Không seed chúng làm `ACTIVE` năm 2026.
2. **Đơn vị áp bậc điện:** công tơ tổng/hợp đồng điện thực tế có thể khác công tơ phòng. Vì chưa làm hóa đơn, số tiền phòng chỉ là tham khảo theo sản lượng phòng. Cần quyết định căn cứ công tơ và định mức người ở trước khi dùng để thu tiền sau này.
3. **Dữ liệu IoT:** chưa kiểm chứng runtime mức độ đầy đủ, `REAL`/`SIMULATED`, reset công tơ và mapping phòng. Nếu không đủ để tính chính xác, hiển thị trạng thái thiếu dữ liệu; không biến ước tính thành khoản phải thu.
4. **Tháng cũ sau chuyển phòng:** service hiện lấy phòng hiện tại. Trong phạm vi này cần tránh gắn nhầm chi phí phòng hiện tại với SV ở tháng cũ; tra cư trú theo tháng là cải tiến có thể làm cùng bước 3 nếu dữ liệu hiện có đủ, còn chia chi phí nhiều phòng thuộc plan hóa đơn sau.
