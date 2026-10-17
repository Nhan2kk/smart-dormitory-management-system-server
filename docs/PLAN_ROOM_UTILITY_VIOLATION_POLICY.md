# Plan: Quy định chậm đóng điện nước và các bước xử lý (bản 3)

> Trạng thái: **ĐÃ TRIỂN KHAI** (16/10/2026), **đã sửa theo review** (17/10/2026, xem mục 7). Server: 191 test qua. Web: tsc + eslint sạch. Mobile: tsc + expo lint sạch.
> Đã deploy. Cần chạy `database/room_utility_violation_policy_schema.sql` một lần trên DB nếu chưa chạy.
> Phạm vi: server (Spring), web BQL và sinh viên (React), mobile (React Native).
> Dựa trên quy định của KTX IUH: đóng từ ngày 1 đến 10, ân hạn 3–5 ngày, xử lý sau ngày 15.

## Thay đổi so với bản 2

| Góp ý | Cách xử lý |
|---|---|
| Không cần nút "Áp dụng theo quy định IUH" | Bỏ nút. Giá trị mặc định của form đã là cấu hình theo IUH |
| Tái phạm theo sinh viên dựa vào đâu? | Giải thích ở mục 1.6: hóa đơn tính theo phòng, nhưng **lỗi vi phạm lưu riêng từng sinh viên** |
| Sau hạn, mỗi ngày đều nhắc nếu chưa đóng | Thêm **nhắc nợ hằng ngày** (mục 1.2, trường `dailyReminderHour`) |
| Khôi phục dịch vụ: BQL khôi phục ngoài thực tế rồi bấm xác nhận | Giữ đúng luồng này (mục 1.5) |
| Cấu hình trên UI phải tường minh | Form chia nhóm, mỗi ô có câu giải thích, có bảng xem trước mốc thời gian (mục 4.3) |
| Comment code bằng tiếng Việt | Áp dụng cho mọi lớp và hàm mới hoặc sửa |
| Không dùng GET | Đọc dữ liệu dùng **POST**. Thao tác đổi trạng thái dùng **PATCH** (mục 3.7) |
| 6 câu hỏi ở mục 8 bản 2 | Theo đề xuất: hạn theo ngày trong tháng, hoãn ghi lỗi khi còn báo cáo chưa xét, có tạm ngưng dịch vụ (tắt được), bỏ tên "Mức 1/2/3", kỷ luật 30 ngày hoặc 3 lỗi trong 12 tháng, ân hạn 5 ngày |

---

## 1. Quy định áp dụng trong hệ thống

Nội dung này **hiển thị cho sinh viên** trên web và mobile. Các con số được lấy từ cấu hình đang có hiệu lực. Số trong ngoặc là mặc định.

### 1.1. Kỳ chốt và hạn đóng
- Kỳ tính tiền là **trọn tháng trước**. Hệ thống chốt chỉ số lúc **00:00 ngày (01)** và phát hành **một hóa đơn tổng cho cả phòng**.
- **Hạn đóng:** hết **(23:59) ngày (10)**. Hạn là ngày đó trong tháng chốt. Nếu ngày hạn không sau ngày chốt thì lấy ngày đó của tháng sau.
- Trước hạn, **chỉ trưởng phòng** được thanh toán (QR toàn bộ số tiền), hoặc nộp tiền mặt tại văn phòng BQL.
- Ứng dụng hiển thị **số tiền mỗi người** = tổng tiền ÷ số thành viên của kỳ, làm tròn lên đến 1.000 ₫. Con số này **chỉ để tham khảo** khi góp tiền cho trưởng phòng. Hệ thống không tạo nợ riêng cho từng người.
- Phát hành trễ (do thiếu dữ liệu công tơ) thì phòng vẫn có **ít nhất (3) ngày** để đóng tính từ lúc phát hành.

### 1.2. Các giai đoạn khi chưa đóng

Ví dụ hóa đơn tháng 10/2026, phát hành 00:00 ngày 01/11:

| Giai đoạn (`stage`) | Tên hiển thị | Bắt đầu lúc | Hệ thống làm gì | Hậu quả |
|---|---|---|---|---|
| `IN_TERM` | Trong hạn | 01/11 00:00 | Thông báo có hóa đơn mới | Không |
| `DUE_SOON` | Sắp hết hạn | 07/11 23:59 (trước hạn **72 giờ**) | Nhắc cả phòng | Không |
| `OVERDUE_IN_GRACE` | Quá hạn, đang trong ân hạn | 10/11 23:59 | Nhắc cả phòng, báo BQL. **Mọi thành viên được đóng thay.** Mở nhận báo cáo | Chưa có |
| `GRACE_FINAL_WARNING` | Cảnh báo cuối | 13/11 23:59 (trước khi hết ân hạn **48 giờ**) | Nhắc cả phòng và BQL giờ ghi lỗi | Chưa có |
| `VIOLATION_PENDING_REVIEW` | Chờ BQL xét báo cáo | 15/11 23:59, nếu còn báo cáo chưa xét | Hoãn ghi lỗi, nhắc BQL mỗi ngày | Chưa có |
| `VIOLATION_RECORDED` | Đã ghi lỗi vi phạm | 15/11 23:59 (hết ân hạn **5 ngày**), hoặc ngay khi BQL xét xong báo cáo | Ghi lỗi vào hồ sơ, đề nghị tạm ngưng dịch vụ | **Lỗi vi phạm**, **có thể bị tạm ngưng điện nước** |
| `DISCIPLINE_PROPOSED` | Đề nghị kỷ luật | 10/12 23:59 (quá hạn **30 ngày**) | Báo BQL đề nghị kỷ luật hoặc chấm dứt hợp đồng | BQL quyết định |
| `PAID` | Đã thanh toán | Khi tiền về | Dừng mọi bước. Nếu đang tạm ngưng thì báo BQL khôi phục | Lỗi đã ghi **vẫn giữ** |

**Nhắc nợ hằng ngày:** từ ngày sau hạn đóng, mỗi ngày lúc **(08:00)** hệ thống gửi một thông báo cho mọi thành viên phòng nếu hóa đơn chưa đóng. Thông báo ghi số ngày quá hạn, số tiền và mốc tiếp theo. Dừng ngay khi phòng đóng tiền.

Giai đoạn chỉ tiến lên, không lùi. Giai đoạn được **suy ra từ các mốc đã xảy ra** (hàm `RoomUtilityBillStage.of(bill)`), nên luôn khớp với dữ liệu.

### 1.3. Ai bị ghi lỗi
Xét lúc hết ân hạn:
1. **Không có báo cáo được BQL chấp nhận:** ghi lỗi `ROOM_UNPAID` cho **mọi thành viên của kỳ** (danh sách `memberIds` chụp lúc phát hành).
2. **Có báo cáo được chấp nhận:** chỉ ghi lỗi cho **những người bị báo**:
   - `REPRESENTATIVE_COLLECTED`: trưởng phòng đã thu tiền nhưng không đóng.
   - `MEMBER_NOT_CONTRIBUTED`: thành viên không góp phần của mình.
3. **Còn báo cáo chưa xét:** hoãn (`VIOLATION_PENDING_REVIEW`) đến khi BQL xét xong. Báo cáo bị bác bỏ không tính.
4. Mỗi sinh viên tối đa **một lỗi cho mỗi hóa đơn**.

### 1.4. Báo cáo tách trách nhiệm
- **Ai gửi được:** thành viên của kỳ, từ lúc quá hạn đến lúc hết ân hạn.
- **Báo ai:** trưởng phòng hoặc thành viên khác của kỳ, không báo chính mình. Loại báo cáo **tự xác định** theo người bị báo: người bị báo là trưởng phòng thì `REPRESENTATIVE_COLLECTED`, còn lại là `MEMBER_NOT_CONTRIBUTED`.
- **Mỗi người một báo cáo cho mỗi hóa đơn.** Rút báo cáo (khi BQL chưa xét) thì được gửi lại.
- **BQL xét:** chấp nhận hoặc bác bỏ, bắt buộc ghi lý do. Người gửi và người bị báo đều nhận kết quả.
- Người bị báo thấy mình bị báo, **không thấy tên người báo**.

### 1.5. Tạm ngưng dịch vụ (cắt điện nước)
`serviceState` của hóa đơn:

| Trạng thái | Nghĩa | Ai chuyển |
|---|---|---|
| `NORMAL` | Bình thường | — |
| `SUSPENSION_PROPOSED` | Hệ thống đề nghị tạm ngưng (lúc ghi lỗi mà vẫn chưa đóng) | Hệ thống |
| `SUSPENDED` | BQL đã tạm ngưng ngoài thực tế và bấm **"Xác nhận đã tạm ngưng"** | BQL |
| `RESTORE_REQUIRED` | Phòng đã đóng đủ, **BQL cần khôi phục** | Hệ thống |
| `NORMAL` (lại) | BQL đã khôi phục ngoài thực tế và bấm **"Xác nhận đã khôi phục"** | BQL |

- BQL có thể chọn **"Không tạm ngưng"** (kèm lý do) khi đang `SUSPENSION_PROPOSED`, trạng thái về `NORMAL`.
- Phòng đang bị tạm ngưng vì một hóa đơn khác thì hóa đơn mới ghi lỗi chuyển thẳng sang `SUSPENDED`. Đóng một hóa đơn mà phòng vẫn còn hóa đơn bị tạm ngưng thì không yêu cầu khôi phục.
- **Hệ thống không điều khiển thiết bị.** Tắt cả bước này bằng `suspensionEnabled = false`.

### 1.6. Kỷ luật và tái phạm
Hệ thống chỉ **đề nghị** (bảng `room_utility_discipline_proposal`), BQL xử lý ngoài hệ thống rồi bấm **"Đã xử lý"** kèm ghi chú.

| Lý do (`DisciplineReason`) | Khi nào | Gắn với |
|---|---|---|
| `OVERDUE_TOO_LONG` | Hóa đơn quá hạn (30) ngày | Phòng (hóa đơn) |
| `REPEATED_VIOLATIONS` | Sinh viên có từ (3) lỗi **còn hiệu lực** trong (12) tháng gần nhất, tính cả lỗi vừa ghi | Sinh viên |

**Vì sao tính tái phạm theo sinh viên được, khi hóa đơn là của phòng?**
- Hóa đơn là của phòng, nhưng khi ghi lỗi, hệ thống tạo **một dòng `room_utility_violation` riêng cho từng sinh viên** (có `studentId`). Danh sách sinh viên lấy từ `memberIds`, chụp lúc phát hành hóa đơn.
- Đếm tái phạm = đếm các dòng lỗi `ACTIVE` của `studentId` đó trong 12 tháng.
- Vì vậy: sinh viên mới vào phòng không có dòng lỗi của kỳ trước, nên không bị tính. Sinh viên chuyển phòng vẫn mang theo các dòng lỗi của mình. Sinh viên được tách trách nhiệm nhờ báo cáo thì không có dòng lỗi.

### 1.7. Thu hồi lỗi
BQL thu hồi một lỗi (`REVOKED`) kèm lý do bắt buộc, ví dụ khi sinh viên khiếu nại đúng. Lỗi đã thu hồi không tính tái phạm.

---

## 2. Đánh giá cấu hình thời gian cũ

| # | Vấn đề | Cách sửa |
|---|---|---|
| T1 | Web mặc định chốt ngày 25, kỳ không trọn tháng | Mặc định chốt 00:00 ngày 01 |
| T2 | Hạn = ngày chốt + `paymentDays` lúc `dueHour`. Muốn "đến hết ngày 10" phải nhập 9 ngày + 23 giờ | Nhập thẳng **ngày hạn trong tháng** và **giờ:phút** |
| T3 | Phát hành trễ làm rút ngắn thời gian đóng | `minPaymentDays` |
| T4 | Ngày chốt bị giới hạn 1–28 | Cho 1–31, có lựa chọn "Ngày cuối tháng" (lưu 31, tự kẹp theo tháng) |
| T5 | Mốc tính bằng khối 24 giờ từ `dueAt`, khó đoán | Tính mọi mốc **một lần lúc phát hành** và lưu vào hóa đơn |
| T6 | Ngưỡng tra lại từ cấu hình mỗi phút | Lưu snapshot mốc vào hóa đơn |
| T7 | Câu hướng dẫn trên form sai ("nhắc trước 1 ngày, 15 phút") | Viết lại |
| T8 | Cột nhắc cũ không còn dùng | Bỏ khỏi entity (cột DB giữ lại, nullable) |
| T9 | Tái phạm tính theo phòng | Tính theo sinh viên (mục 1.6) |
| T10 | Hạn mặc định 17:00 | Mặc định 23:59 |

Cơ chế lịch cũ (chốt tự động, phiên bản cấu hình có ngày hiệu lực, múi giờ Việt Nam, bù kỳ bị lỡ) được **giữ nguyên**.

### 2.1. Các trường cấu hình

| Trường | Tên trên UI | Mặc định | Ràng buộc |
|---|---|---|---|
| `closeDay` | Ngày chốt chỉ số | 1 | 1–31 (31 = cuối tháng) |
| `closeHour` | Giờ chốt | 0 | 0–23 |
| `dueDayOfMonth` | Hạn đóng: ngày | 10 | 1–31 |
| `dueHour`, `dueMinute` | Hạn đóng: lúc | 23:59 | 0–23, 0–59 |
| `minPaymentDays` | Thời gian đóng tối thiểu khi phát hành trễ | 3 ngày | 1–15 |
| `dueSoonWarningHours` | Nhắc sắp hết hạn trước | 72 giờ | 1–720, nhỏ hơn khoảng từ chốt đến hạn |
| `dailyReminderHour` | Giờ gửi nhắc nợ hằng ngày | 8 | 0–23 |
| `gracePeriodDays` | Ân hạn sau hạn đóng | 5 ngày | 1–30 |
| `finalWarningHoursBeforeGraceEnd` | Cảnh báo cuối trước khi hết ân hạn | 48 giờ | 1 ≤ x < ân hạn × 24 |
| `suspensionEnabled` | Đề nghị tạm ngưng điện nước khi hết ân hạn | Bật | |
| `disciplineOverdueDays` | Đề nghị kỷ luật khi quá hạn | 30 ngày | > ân hạn, ≤ 180 |
| `disciplineViolationCount` | Đề nghị kỷ luật khi sinh viên có số lỗi | 3 | 2–12 |
| `disciplineWindowMonths` | … trong vòng | 12 tháng | 1–24 |
| `automaticIssue` | Tự động phát hành | Bật | |
| `effectiveFrom` | Có hiệu lực từ | — | Phải ở tương lai |

Cột cũ `paymentDays` (NOT NULL trong DB) vẫn được ghi, lưu số ngày từ ngày chốt đến hạn để tham khảo. Hóa đơn của cấu hình cũ (chưa có `dueDayOfMonth`) vẫn dùng công thức cũ.

---

## 3. Backend

### 3.1. Enum (`enums/`)

```java
RoomUtilityBillStage   { IN_TERM, DUE_SOON, OVERDUE_IN_GRACE, GRACE_FINAL_WARNING,
                         VIOLATION_PENDING_REVIEW, VIOLATION_RECORDED, DISCIPLINE_PROPOSED, PAID }
RoomServiceState       { NORMAL, SUSPENSION_PROPOSED, SUSPENDED, RESTORE_REQUIRED }
ViolationTarget        { ROOM, REPORTED_MEMBERS }      // giá trị cũ "REPRESENTATIVE" đọc thành REPORTED_MEMBERS
ViolationReason        { ROOM_UNPAID, REPRESENTATIVE_COLLECTED, MEMBER_NOT_CONTRIBUTED }
ViolationStatus        { ACTIVE, REVOKED }
UtilityReportType      { REPRESENTATIVE_COLLECTED, MEMBER_NOT_CONTRIBUTED }
UtilityReportStatus    { PENDING, ACCEPTED, REJECTED, WITHDRAWN }
DisciplineReason       { OVERDUE_TOO_LONG, REPEATED_VIOLATIONS }
DisciplineStatus       { OPEN, HANDLED }
BillMilestoneKey       { DUE_SOON, DUE, FINAL_WARNING, GRACE_END, DISCIPLINE }
```

`status` của hóa đơn (`PENDING`/`OVERDUE`/`PAID`) giữ dạng chuỗi như cũ, vì luồng SePay và đối soát đang dùng.

### 3.2. Entity
- **`RoomUtilitySchedule`:** các trường ở mục 2.1. Bỏ `warningHours`, `level2OverdueDays`, `violationOverdueDays`, `level3OverdueDays`, `level3OverdueCount`.
- **`RoomUtilityBill`:**
  - Mốc kế hoạch: `dueSoonAt`, `dueAt`, `finalWarningAt`, `graceEndsAt`, `disciplineAt`
  - Snapshot cấu hình: `scheduleId`, `dailyReminderHour`, `suspensionEnabled`
  - Trạng thái: `stage`, `serviceState`, `violationTarget`
  - Mốc đã xảy ra: `dueSoonNotifiedAt`, `overdueNotifiedAt`, `finalWarningNotifiedAt`, `lastDailyReminderOn`, `violationReviewHeldAt`, `violationRecordedAt`, `suspensionProposedAt`, `serviceSuspendedAt`, `restoreRequestedAt`, `serviceRestoredAt`, `serviceActionBy`, `serviceNote`, `disciplineProposedAt`
  - Bỏ khỏi entity: `warningLevel`, `level1WarnedAt`, `level2WarnedAt`, `level3FlaggedAt`, `dayReminderAt`, `minuteReminderAt`, `dueReminderAt`
- **`RoomUtilityReport`:** thêm `accusedStudentId`, `type`, `status`, `reviewedBy`, `reviewedAt`, `reviewNote`, `withdrawnAt`. Giữ `representativeId` (trưởng phòng lúc báo) và ràng buộc một báo cáo mỗi người mỗi hóa đơn.
- **`RoomUtilityViolation`:** `reason` thành enum, thêm `status`, `reportId`, `revokedBy`, `revokedAt`, `revokeReason`.
- **Mới `RoomUtilityDisciplineProposal`:** `id`, `billId`, `roomId`, `roomCode`, `studentId` (null nếu theo phòng), `reason`, `violationCount`, `status`, `createdAt`, `handledBy`, `handledAt`, `handledNote`. Unique `(billId, studentId, reason)`.

### 3.3. Lớp mới (package `service.roomutility`)

| Lớp | Trách nhiệm |
|---|---|
| `RoomUtilityPolicy` | Giá trị các ngưỡng của một phiên bản cấu hình, kèm mặc định IUH |
| `BillMilestoneCalculator` | Tính hạn đóng và các mốc theo múi giờ Việt Nam |
| `RoomUtilityDirectory` | Thành viên phòng, thành viên kỳ, tên, MSSV, danh sách BQL |
| `RoomUtilityNotifier` | Ghi outbox thông báo (phòng, BQL, từng sinh viên) và audit |
| `RoomUtilityEscalationService` | Chạy mỗi phút cho từng hóa đơn chưa đóng: chuyển giai đoạn, nhắc hằng ngày |
| `RoomUtilityViolationService` | Ghi lỗi, thu hồi lỗi, đếm tái phạm, đề nghị kỷ luật |
| `RoomUtilityReportService` | Gửi, rút, xét báo cáo |
| `RoomUtilitySuspensionService` | Đề nghị, xác nhận tạm ngưng, khôi phục, không tạm ngưng |

`RoomUtilityService` giữ phần đại diện, phát hành, thanh toán, tìm kiếm, cấu hình.

### 3.4. API

Quy ước: **đọc dữ liệu dùng POST, đổi trạng thái dùng PATCH, không dùng GET.**

| Method | Đường dẫn | Ai | Việc |
|---|---|---|---|
| POST | `/management/utility-tariffs/billing-schedule/preview` | BQL cấu hình | Tính thử các mốc cho một tháng mẫu |
| POST | `/student/room-utilities/policy` | Sinh viên | Quy định đang áp dụng và mốc ví dụ |
| POST | `/student/room-utilities/report` | Sinh viên | Gửi báo cáo `{billId, accusedStudentId, content}` |
| PATCH | `/student/room-utilities/report/withdraw` | Sinh viên | Rút báo cáo `{id}` |
| POST | `/student/room-utilities/reports` | Sinh viên | Báo cáo của tôi và báo cáo về tôi `{id: billId}` |
| POST | `/management/room-utilities/reports/pending` | BQL | Hàng đợi báo cáo chờ xét |
| PATCH | `/management/room-utilities/reports/review` | BQL | `{id, decision, note}` |
| PATCH | `/management/room-utilities/violations/revoke` | BQL | `{id, reason}` |
| PATCH | `/management/room-utilities/service/suspend` | BQL | Xác nhận đã tạm ngưng `{billId, note}` |
| PATCH | `/management/room-utilities/service/skip` | BQL | Không tạm ngưng `{billId, note}` |
| PATCH | `/management/room-utilities/service/restore` | BQL | Xác nhận đã khôi phục `{billId, note}` |
| POST | `/management/room-utilities/discipline-proposals` | BQL | Danh sách đề nghị kỷ luật `{status}` |
| PATCH | `/management/room-utilities/discipline-proposals/handle` | BQL | `{id, note}` |
| POST | `/management/room-utilities/search` | BQL | Thêm lọc `stages[]`, `serviceStates[]`, `pendingReportsOnly` |

### 3.5. DTO `Bill`: trường cho UI
`stage`, `serviceState`, `milestones[] {key, at, reached}`, `nextMilestone`, `memberCount`, `sharePerMember`, `payableBy` (`REPRESENTATIVE_ONLY` / `ALL_MEMBERS`), `canPay`, `canReport`, `reportDeadline`, `reportableMembers[]`, `myReport`, `reportedAgainstMe`, `pendingReportCount`, `violationTarget`, `violatedStudents[]`, `overdueDays` (theo ngày lịch Việt Nam), `serviceSuspendedAt`, `restoreRequestedAt`, `serviceNote`, `disciplineProposedAt`.

### 3.6. Thông báo
`ISSUED`, `DUE_SOON`, `OVERDUE` + `STAFF_OVERDUE`, `DAILY:{ngày}`, `FINAL_WARNING` + `STAFF_FINAL_WARNING`, `REPORT_SUBMITTED`, `REPORT_REVIEWED`, `STAFF_REVIEW_PENDING:{ngày}`, `VIOLATION:{studentId}`, `VIOLATION_ROOM`, `STAFF_VIOLATION`, `SUSPENSION_PROPOSED`, `SERVICE_SUSPENDED`, `RESTORE_REQUIRED`, `SERVICE_RESTORED`, `DISCIPLINE` + `STAFF_DISCIPLINE`, `REPEAT:{studentId}`, `VIOLATION_REVOKED`.

### 3.7. Migration
File `database/room_utility_violation_policy_schema.sql` (idempotent, chạy trước khi deploy khi môi trường dùng `validate`; với `update` thì Hibernate tự thêm cột, vẫn cần chạy để chép dữ liệu cũ và nới CHECK constraint):
1. Thêm cột cấu hình mới, chép giá trị từ cột cũ.
2. Thêm cột hóa đơn mới. Chép `level2WarnedAt` → `finalWarningNotifiedAt`, `level1WarnedAt` → `dueSoonNotifiedAt`, `level3FlaggedAt` → `disciplineProposedAt`, `violation_target` `REPRESENTATIVE` → `REPORTED_MEMBERS`.
3. Báo cáo cũ: `accused_student_id = representative_id`, `type = REPRESENTATIVE_COLLECTED`, `status` = `ACCEPTED` nếu hóa đơn đã ghi lỗi trưởng phòng, ngược lại `PENDING`.
4. Lỗi cũ: `status = ACTIVE`. Nới CHECK constraint `reason`.
5. Tạo bảng `room_utility_discipline_proposal`.

Code vẫn chạy được khi chưa chạy migration: giá trị null được hiểu theo mặc định.

---

## 4. Web

### 4.1. Sinh viên
- Huy hiệu giai đoạn bằng chữ, có màu và icon.
- **Dòng thời gian** 5 mốc: ngày giờ cụ thể, đã qua / sắp tới, hậu quả.
- **Mốc tiếp theo** ở đầu thẻ hóa đơn.
- Số tiền mỗi người (tham khảo), ai được đóng lúc này.
- Banner tạm ngưng dịch vụ.
- Hộp báo cáo: chọn người bị báo, mô tả. Xem trạng thái báo cáo, rút báo cáo.
- Tab lỗi vi phạm: lý do, trạng thái, số lỗi trong 12 tháng so với ngưỡng.
- Mục **Quy định đóng điện nước** dựng từ API `/policy`.

### 4.2. BQL
- Bảng hóa đơn: cột Giai đoạn, Mốc tiếp theo, Dịch vụ, Báo cáo chờ xét. Lọc theo giai đoạn và dịch vụ.
- Tab **Báo cáo chờ xét** (chấp nhận / bác bỏ + lý do).
- Tab **Tạm ngưng dịch vụ** (xác nhận tạm ngưng / không tạm ngưng / xác nhận đã khôi phục).
- Tab **Đề nghị kỷ luật** (đánh dấu đã xử lý).
- Tab **Lỗi vi phạm**: thêm trạng thái và nút thu hồi.

### 4.3. Cấu hình lịch chốt
- 5 nhóm: **Chốt chỉ số** · **Hạn đóng** · **Nhắc nhở** · **Ân hạn và xử lý** · **Kỷ luật**.
- Mỗi ô có nhãn, đơn vị và câu giải thích viết theo ví dụ cụ thể.
- **Bảng xem trước** các mốc của một tháng mẫu, cập nhật khi sửa ô (gọi `/preview`).
- Kiểm tra ràng buộc ngay trên form. Lỗi từ API hiện bằng toast.
- Không có nút "Áp dụng theo quy định IUH".

## 5. Mobile
- `src/enums/room-utility.enum.ts`, `src/models/room-utility.model.ts`, `src/services/room-utility.service.ts`.
- Màn hình hóa đơn: huy hiệu giai đoạn, dòng thời gian, mốc tiếp theo, số tiền mỗi người, banner tạm ngưng, báo cáo (chọn người, rút), lỗi vi phạm có trạng thái.

## 6. Kiểm thử
- `BillMilestoneCalculatorTests`: chốt ngày 1 / 25 / cuối tháng, tháng 2, hạn sang tháng sau, phát hành trễ, cấu hình cũ.
- `RoomUtilityEscalationServiceTests`: từng giai đoạn, nhắc hằng ngày đúng một lần mỗi ngày, server tắt qua nhiều mốc, đã trả thì dừng.
- `RoomUtilityViolationServiceTests`: không báo cáo, báo cáo chấp nhận, bác bỏ, hoãn khi chờ xét, tái phạm theo sinh viên, thu hồi.
- `RoomUtilityReportServiceTests`: quyền, hạn gửi, gửi lại sau khi rút, ẩn tên người báo.
- `RoomUtilitySuspensionServiceTests`: đề nghị, tạm ngưng, đóng tiền yêu cầu khôi phục, nhiều hóa đơn, tắt tính năng.
- Cập nhật `RoomUtilityServiceTests`, `RoomUtilitySchedulerTests`, `RoomUtilitySchemaTests`.
- Web: build, lint. Mobile: typecheck, lint.

---

## 7. Sửa sau review (17/10/2026)

| # | Vấn đề | Cách sửa | Test |
|---|---|---|---|
| R1 | Tự động chốt lấy ngày chốt của cấu hình **hiện tại** để đoán mốc. Đổi lịch (ngày 1 → ngày 20) khi kỳ ngày 1 chưa chốt thì kỳ đó bị bỏ qua và gộp vào kỳ ngày 20 | `RoomUtilityScheduleService.nextCutoff(after, now)`: mỗi tháng tính mốc theo **từng phiên bản**; mốc chỉ hợp lệ khi chính phiên bản đó có hiệu lực tại mốc; chọn mốc sớm nhất. `automaticIssue` dùng hàm này, mỗi lượt chốt một kỳ | `switchingCloseDayStillClosesThePendingPeriodOfTheOldSchedule`, `cutoffOnlyCountsWhenItsOwnVersionIsInEffect`, `automaticIssueUsesPerVersionCutoff` |
| R2 | Ghi lỗi và xét tái phạm lấy cấu hình theo **ngày phát hành**, trong khi các mốc chụp theo **ngày chốt** | `policyOfBill(bill)` đọc đúng phiên bản theo `scheduleId` đã lưu | `repeatThresholdComesFromTheBillsOwnScheduleSnapshot` |
| R3 | Hóa đơn chốt lúc chưa có cấu hình lưu `scheduleId = null`, bị hiểu nhầm là hóa đơn cũ và tra lại cấu hình theo ngày | `scheduleId = "DEFAULT"` (`RoomUtilityPolicy.DEFAULT_SCHEDULE_ID`) nghĩa là dùng mặc định cố định. `null` chỉ còn là hóa đơn trước bản 3; lần quét đầu ghi luôn snapshot cho hóa đơn đó | `billSnapshottedWithDefaultsIgnoresScheduleCreatedLater`, `legacyBillWithoutMilestonesIsFilledFromItsDueDate` |
| R4 | Form cấu hình luôn mở bằng giá trị mặc định; sửa một ô rồi lưu làm các ô khác quay về mặc định | Form nạp phiên bản mới nhất (trừ thời điểm hiệu lực), hiện "Đang sửa từ phiên bản có hiệu lực từ … (đang áp dụng / sắp áp dụng)"; "Đặt lại" quay về phiên bản đó; cấu hình cũ chưa có hạn theo ngày thì nhắc kiểm tra | Web tsc + eslint (chưa kiểm tra trên trình duyệt) |

Quy tắc đọc snapshot cấu hình của hóa đơn:

| `scheduleId` | Nghĩa | Quy tắc dùng |
|---|---|---|
| `"DEFAULT"` | Lúc chốt chưa có cấu hình | `RoomUtilityPolicy.DEFAULT`, không tra lại |
| ID phiên bản | Snapshot lúc chốt | Đúng phiên bản đó (phiên bản không bao giờ sửa/xóa) |
| `null` | Hóa đơn trước bản 3 | Phiên bản có hiệu lực lúc phát hành; lần quét đầu ghi snapshot |

