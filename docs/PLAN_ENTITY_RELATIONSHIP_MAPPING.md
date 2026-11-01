# Kế hoạch map lại quan hệ giữa các entity (PostgreSQL)

> **Cập nhật 01/11/2026:** Bộ kiểm thử tự động, fixture và script test của server đã được gỡ theo yêu cầu. Các lệnh và kết quả kiểm thử bên dưới được giữ làm ghi chép lịch sử.

> **Cập nhật local ngày 26/10/2026:** yêu cầu mới là mọi bảng PostgreSQL cùng thuộc một mạng quan hệ, các quan hệ khai báo trực tiếp trong entity, và gom service cùng đối tượng. Mục **16–18** là thiết kế/trạng thái hiện tại trên working tree `main`; các nhận định giai đoạn 1 về `NO_CONSTRAINT`, 68 quan hệ, không đổi schema và deploy không migration ở các mục cũ chỉ còn là mốc lịch sử. Migration đã áp dụng trên Supabase ngày 26/10/2026; kết quả và seed 21 bảng ở mục 18.


> Phạm vi: `smart-dormitory-management-system-server`.
> Chỉ áp dụng cho entity JPA lưu trong PostgreSQL. Các document MongoDB (`AuditLog`, `Notify`, `Announcement`) **không** thuộc phạm vi này.
> Nhánh triển khai: `fix/update-map-entity`, mốc code trước refactor: `a4265d8`.
> Rà soát và triển khai ngày 26/10/2026. Trạng thái kiểm chứng được ghi ở mục 13; không coi việc sửa code là đã nghiệm thu PostgreSQL/FE.

---

## 0. Mục tiêu và các điều kiện bất biến

**Mục tiêu:** thay các tham chiếu dạng chuỗi ID giữa các entity PostgreSQL (`studentId`, `billId`, `roomId`…) bằng quan hệ hướng đối tượng thật (`@ManyToOne` / `@OneToOne`), để code khớp với sơ đồ lớp.

**Được phép thay đổi:** code bên trong (entity, service, repository, mapper, truy vấn) và cách logic đọc/ghi dữ liệu.

**Bắt buộc giữ nguyên:**

| # | Bất biến | Cách đảm bảo |
|---|----------|--------------|
| B1 | **Đầu vào của mọi API**: URL, method, path/query param, request body (tên trường, kiểu, định dạng ID dạng chuỗi) | Giữ nguyên endpoint, phân quyền, validation và trường DTO request; chỉ đổi lời gọi accessor entity trong thân hàm khi cần. **Ngoại lệ có chủ đích:** 42 API đọc dữ liệu dạng GET được đổi sang POST theo yêu cầu, cùng lúc cập nhật web và mobile (mục 15); tên trường bộ lọc, giá trị mặc định, phân quyền và response giữ nguyên |
| B2 | **Đầu ra của mọi API**: mã HTTP, cấu trúc JSON, tên trường, giá trị (gồm cả các trường `studentId`, `billId`… trong response), thông báo lỗi | Giữ nguyên trường DTO response; cho phép sửa thân factory `from(...)`/mapper để lấy ID qua accessor mới. Kiểm chứng bằng so sánh response trước/sau (mục 9) |
| B3 | **Kết quả nghiệp vụ**: cùng input thì cùng dữ liệu được ghi và cùng output | Mỗi commit chạy lại bộ kiểm thử hợp đồng API và các luồng end-to-end (mục 9) |
| B4 | **Tên cột và dữ liệu cũ** giữ nguyên; giai đoạn 1 không đổi schema | Yêu cầu nối toàn bộ bảng ở mục 16 bổ sung rõ 7 cột tham chiếu nullable và nới nullability cho sentinel đại diện; có migration riêng, không reset DB |
| B5 | MongoDB không liên quan | Không đụng `AuditLog`, `Notify`, `Announcement`; tham chiếu Mongo → PostgreSQL vẫn là ID |
| B6 | Khóa, version và thứ tự ghi trong luồng tiền/giường | Giữ `@Version`, truy vấn khóa, ranh giới transaction, idempotency webhook và thời điểm phát sự kiện sau commit |

---

## 1. Hiện trạng (đã kiểm tra trong code)

- Spring Boot **4.1.0**, Java **21**; runtime đã xác nhận Hibernate **7.4.1.Final**, PostgreSQL.
- Schema do Hibernate tự sinh: `spring.jpa.hibernate.ddl-auto=update`; không có Flyway/Liquibase. Script SQL thủ công nằm trong `src/main/resources/database/` (26 file).
- `spring.jpa.open-in-view=false`: truy cập quan hệ LAZY ngoài transaction sẽ ném `LazyInitializationException`.
- Trước refactor: **53 entity JPA**, **46 entity dùng Lombok `@Data`**. Các lớp Mongo và lớp nhúng không được cộng vào số entity JPA. Các quan hệ JPA trước đây chưa được loại khỏi `toString`/`equals`/`hashCode`.
- Không controller nào trả entity PostgreSQL trực tiếp ra JSON. Response đều đi qua DTO trong `dto/` và `mapper/`. `AuditLogController.getLatest()` trả `List<AuditLog>` nhưng đó là MongoDB.
- `User` kế thừa theo `InheritanceType.JOINED`; `Student`/`Employee` dùng `@PrimaryKeyJoinColumn(name = "user_id")`. Comment ở `Bed`, `Registration`, `CheckInRecord` nói "không dùng FK vì JOINED", nhưng điều này không đúng: vẫn có thể `@ManyToOne Student` trỏ tới `students.user_id`.
- Test:
  - Trước refactor có **62 file Java trong `src/test`**, gồm test và fixture; 38 file có sử dụng Mockito.
  - 1 lớp `@SpringBootTest` **chưa cấu hình H2 riêng**: vẫn nạp `application.properties` và `.env`. Không chạy lớp này với môi trường DB thật. Nó không phải bằng chứng đã có test context H2 an toàn.
  - Có các test H2 thuần Hibernate cho schema điện nước, hoàn tiền và cấu hình nhắc hạn.
  - Bộ Postman trong `postman/`.
- **Những chỗ code sẽ phải sửa** (đếm bằng grep; số lời gọi là giới hạn trên vì có lẫn getter của DTO request):

| Loại | Số lượng | Vị trí |
|---|---|---|
| `setStudentId(` / `getStudentId()` | 24 / 138 | rải trong `service/`, `mapper/` |
| `setRoomId(` / `getRoomId()` | 9 / 34 | chủ yếu `service/RoomUtilityService.java`, `service/roomutility/*`, IoT |
| `setBillId(` / `getBillId()` | 7 / 18 | SePay, sửa chữa, điện nước |
| `setRepresentativeId(` / `getRepresentativeId()` | 6 / 32 | điện nước |
| Các trường còn lại ở mục 3 | 1–8 mỗi trường | xem bảng mục 3 |
| JPQL dùng thuộc tính ID | 20 lần xuất hiện (`bed.studentId` ×16, `r.studentId` ×3, `r2.studentId` ×1) | `BedRepository`, `ResidencyRecordRepository`, `RoomCheckoutRequestRepository`; có cả alias trong subquery |
| JPQL tạo trực tiếp bằng `EntityManager` | 8 lần xuất hiện | `StudentResidencyResolver.resolve` (6), `AdminDashboardQueryRepository` (2). Không được kiểm tra bằng việc chỉ khởi tạo repository interface; phải thực thi đường gọi thật. |
| **Criteria API dùng tên thuộc tính dạng chuỗi** (không được trình biên dịch kiểm tra) | 18 lần xuất hiện | `BillService` (2), `SepayReconciliationService` (5, gồm `roomUtilityBillId`), `RegistrationRepresentativeService` (1), `ResidencyRecordService` (4), `StudentResidencyResolver` (6). Số dòng thay đổi sau refactor; tìm theo thuộc tính và tên hàm. |
| Hàm repository suy diễn theo `…Id` | 59 | `repository/` (xem mục 2.4) |
| Native query | 1 | `SepayTransactionRepository` (INSERT theo tên cột, không bị ảnh hưởng) |

---

## 2. Thiết kế đích

### 2.1 Mẫu entity sau khi map

```java
/** Sinh viên của hóa đơn. */
@ManyToOne(fetch = FetchType.LAZY, optional = false)
@JoinColumn(name = "student_id", nullable = false,
        foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))   // giai đoạn 2 mới bật FK
@ToString.Exclude
@EqualsAndHashCode.Exclude
private Student student;

/** Id sinh viên, dùng cho mapper/response; không khởi tạo proxy. */
public String studentId() {
    return student == null ? null : student.getId();
}
```

**Quy tắc chung:**
1. Trường chuỗi tham chiếu thông thường **bị bỏ**; quan hệ trở thành trường ghi của cột cũ. Hai scalar khóa chính shared PK ở 5.1–5.2 vẫn giữ `@Id`; 3 trường được hoãn được ghi rõ ở mục 3.
2. `fetch = FetchType.LAZY` cho mọi quan hệ mới. Đây là cấu hình đích; phải đo SQL thật để xác nhận, nhất là quan hệ `User` đa hình và shared primary key.
3. Accessor `xxxId()` (không có tiền tố `get`) trả ID từ proxy. Hibernate trả ID của proxy **mà không truy vấn DB**, nên hiệu năng giống hệt việc đọc chuỗi trước đây.
   - Không đặt tên `getStudentId()`, để tránh Spring Data và Jackson coi đó là một thuộc tính trùng tên (xem 2.4).
4. `@ToString.Exclude` + `@EqualsAndHashCode.Exclude` trên **mọi** trường quan hệ, cả cũ lẫn mới.
5. Giai đoạn 1 chỉ có quan hệ một chiều. Mục 16 bổ sung chiều ngược trên 5 model gốc bằng `mappedBy`, LAZY, không cascade và không orphanRemoval; việc ghi vẫn ở phía entity con.
6. `ConstraintMode.NO_CONSTRAINT` ở giai đoạn 1 chỉ ngăn Hibernate sinh FK vật lý; **không** tự đảm bảo mọi thao tác `persist`, `merge`, truy vấn hoặc dereference chấp nhận ID mồ côi. Phải có test thực tế ở mục 9. Bật FK là giai đoạn 2.
7. Kiểu đích cụ thể nhất có thể:
   - `Student` cho ID sinh viên.
   - `User` cho ID người thực hiện, vì có thể là admin, nhân viên hoặc sinh viên.

### 2.2 Thành phần chuyển ID → tham chiếu entity

Thêm một lớp dùng chung để service đổi ID nhận từ request thành tham chiếu, **không** phát sinh câu SELECT (giữ nguyên số truy vấn như khi gán chuỗi):

```java
package fit.se.smartdormitorymanagementsystemserver.common.persistence;

/** Chuyển ID dạng chuỗi (từ request/DTO) thành tham chiếu entity mà không truy vấn DB. */
@Component
public class EntityReferenceResolver {
    private final EntityManager entityManager;

    public EntityReferenceResolver(EntityManager entityManager) { this.entityManager = entityManager; }

    public <T> T reference(Class<T> type, Object id) {
        if (id == null) return null;
        return entityManager.getReference(type, id);
    }

    public Student student(String id) { return reference(Student.class, id); }
    public User user(String id) { return reference(User.class, id); }
    public Room room(String id) { return reference(Room.class, id); }
    public Bill bill(String id) { return reference(Bill.class, id); }
    public RoomUtilityBill roomUtilityBill(String id) { return reference(RoomUtilityBill.class, id); }
    public SepayTransaction sepayTransaction(Long id) { return reference(SepayTransaction.class, id); }
    // … một phương thức cho mỗi kiểu đích ở mục 3
}
```

Không tự `trim()` hoặc đổi `""`/chuỗi chỉ chứa khoảng trắng thành `null`: đó là thay đổi dữ liệu và có thể vi phạm NOT NULL. Kiểm tra tồn tại/chuẩn hóa vẫn nằm ở luồng nghiệp vụ hiện có, không thêm SELECT trong resolver.

Mỗi chỗ ghi được đổi như sau:
- `bill.setStudentId(studentId)` → `bill.setStudent(references.student(studentId))`.
- Nếu service **đã** load sẵn entity (ví dụ `Student student = studentRepository.findById(...)`) thì gán thẳng entity đó. Không gọi lại resolver.

### 2.3 Đọc dữ liệu

- `x.getStudentId()` → `x.studentId()`. Giá trị y hệt, không thêm truy vấn.
- Chỗ nào trước đây lấy ID rồi gọi repository để load đối tượng (ví dụ `studentRepository.findById(bill.getStudentId())`) **có thể** đổi thành `bill.getStudent()`. Chỉ làm khi đang trong transaction, và phải giữ nguyên xử lý khi không tìm thấy (ném cùng exception, cùng thông báo lỗi).

### 2.4 Repository và truy vấn

| Loại | Cách đổi | Ghi chú |
|---|---|---|
| Hàm suy diễn `findByStudentId…`, `existsByStudentIdAndStatus…`, `findByRoomId…` | Dùng đường dẫn rõ ràng: `findByStudent_Id…`, `existsByStudent_IdAndStatus…`, `findByRoom_Id…`; cập nhật các chỗ gọi và mock tương ứng | Tránh phụ thuộc cách Spring Data tách camel case. Với khóa chính `RoomUtilityAccount.roomId`, `findById` vẫn giữ nguyên. |
| JPQL `@Query` dùng `x.studentId` | Đổi thành `x.student.id` | 20 lần xuất hiện trong 3 repository, gồm alias `r2` trong subquery (mục 1) |
| Criteria API `root.get("studentId")` | Đổi thành `root.get("student").get("id")` | 18 lần xuất hiện ở mục 1, gồm biến thể `root.<String>get(...)`. **Không** được trình biên dịch kiểm tra. |
| `cb.like(cb.lower(root.get("billId")), …)` | `cb.like(cb.lower(root.get("bill").get("id")), …)` | `SepayReconciliationService` |
| Native query | Không đổi | Dùng tên cột |

Tìm cả method reference (`Student::getStudentId` theo kiểu nguồn thực tế), Lombok builder, callback entity và `Sort`/tên thuộc tính động. Riêng các nhánh OR của đối soát SePay phải kiểm tra dữ liệu có các quan hệ khác bằng `null`, tránh implicit INNER JOIN làm mất giao dịch. Không thêm JOIN FETCH vào truy vấn có khóa/phân trang nếu chưa kiểm chứng.

`@JoinColumn` phải giữ cả **kiểu/độ dài, nullability, tính cập nhật và constraint/index** cũ. Ví dụ `ResidencyRecord.registration_id` dài 40 dù `Registration.id` dài 36; `RoomUtilityBill.schedule_id` dài 36 dù `RoomUtilitySchedule.id` mặc định dài 255. Dùng `columnDefinition = "varchar(n)"` cho các cột chuỗi chuyển đổi để giữ độ dài, sau đó đối chiếu metadata/schema. Không chỉ kiểm tra tên cột.

---

## 3. Danh mục quan hệ sẽ map

Ký hiệu:
- `!` cột NOT NULL.
- Bội số ghi theo chiều *entity nguồn → đích*.
- Entity không khai báo `@Column(name)` dùng quy tắc mặc định camelCase → snake_case của Spring. Tên cột thực tế phải xác minh bằng `\d <bảng>` ở bước chuẩn bị (mục 6, bước 0).

**Mốc danh mục giai đoạn 1:** 68 quan hệ dưới đây; các thay đổi bổ sung và giá trị kiểm toán cần giữ của yêu cầu hiện tại nằm ở mục 16. Danh mục test hiện có 76 quan hệ phía giữ khóa ngoại.

### 3.1 Người dùng & phân quyền

| Entity | Trường cũ (bỏ) | Cột | Quan hệ mới | Đích | Bội số |
|---|---|---|---|---|---|
| UserPermission | `userId` ! | `user_id` | `user` | User | * → 1 |
| UserPermission | `grantedBy` ! | `granted_by` | `grantedBy` | User | * → 1 |
| UserPermissionConfiguration | `userId` (PK) | `user_id` | `user` (`@OneToOne @MapsId`) | User | 0..1 → 1 |
| UserPermissionConfiguration | `configuredBy` ! | `configured_by` | `configuredBy` | User | * → 1 |
| RolePermission | `grantedBy` ! | `granted_by` | **Giữ chuỗi** (mục 5.8) | — | ID người dùng hoặc `SYSTEM` |
| Attachment | `uploadedBy` | `uploaded_by` | `uploader` | User | * → 0..1 |

### 3.2 Đăng ký, lưu trú, nhận phòng

| Entity | Trường cũ (bỏ) | Cột | Quan hệ mới | Đích | Bội số |
|---|---|---|---|---|---|
| Registration | `studentId` ! | `student_id` | `student` | Student | * → 1 |
| ResidencyRecord | `studentId` ! | `student_id` | `student` | Student | * → 1 |
| ResidencyRecord | `registrationId` | `registration_id` | `registration` | Registration | * → 0..1 |
| ResidencyRecord | `roomTransferRequestId` | `room_transfer_request_id` | `roomTransferRequest` | RoomTransferRequest | * → 0..1 |
| ResidencyRecord | `roomCheckoutRequestId` | `room_checkout_request_id` | `roomCheckoutRequest` | RoomCheckoutRequest | * → 0..1 |
| CheckInRecord | `studentId` ! | `student_id` | `student` | Student | * → 1 |
| CheckInRecord | `roomTransferRequestId` | `room_transfer_request_id` | `roomTransferRequest` | RoomTransferRequest | * → 0..1 |
| Bed | `studentId` | `student_id` | `student` | Student | * → 0..1 |
| CampaignTermReminder | `campaignId` ! | `campaign_id` | `campaign` | RegistrationCampaign | * → 1 |

### 3.3 Chuyển phòng, trả phòng, hoàn tiền

| Entity | Trường cũ (bỏ) | Cột | Quan hệ mới | Đích | Bội số |
|---|---|---|---|---|---|
| RoomTransferRequest | `studentId` ! | `student_id` | `student` | Student | * → 1 |
| RoomTransferRequest | `originCheckInId` | `origin_check_in_id` | `originCheckIn` | CheckInRecord | * → 0..1 |
| RoomCheckoutRequest | `studentId` ! | `student_id` | `student` | Student | * → 1 |
| RefundLog | `studentId` ! | `student_id` | `student` | Student | * → 1 |
| RefundLog | `refundedById` | `refunded_by_id` | `refundedBy` | User | * → 0..1 |

### 3.4 Hóa đơn & thanh toán SePay

| Entity | Trường cũ (bỏ) | Cột | Quan hệ mới | Đích | Bội số |
|---|---|---|---|---|---|
| Bill | `studentId` ! | `student_id` | `student` | Student | * → 1 |
| BillPaymentAttempt | `sepayTransactionId` (Long) | `sepay_transaction_id` | `sepayTransaction` | SepayTransaction | * → 0..1 |
| RegistrationPaymentAttempt | `sepayTransactionId` (Long) | `sepay_transaction_id` | `sepayTransaction` | SepayTransaction | * → 0..1 |
| SepayTransaction | `registrationId` | `registration_id` | `registration` | Registration | * → 0..1 |
| SepayTransaction | `billId` | `bill_id` | `bill` | Bill | * → 0..1 |
| SepayTransaction | `roomUtilityBillId` | `room_utility_bill_id` | `roomUtilityBill` | RoomUtilityBill | * → 0..1 |

### 3.5 Sửa chữa – bảo trì

| Entity | Trường cũ (bỏ) | Cột | Quan hệ mới | Đích | Bội số |
|---|---|---|---|---|---|
| SupportMaintenanceRequest | `studentId` ! | `student_id` | `student` | Student | * → 1 |
| SupportMaintenanceRequest | `billId` | `bill_id` | `bill` | Bill | * → 0..1 |
| SupportMaintenanceRequest | `originCheckInAssetId` | `origin_check_in_asset_id` | `originCheckInAsset` | **Asset** (xem 5.9) | * → 0..1 |

### 3.6 Điện nước theo phòng (RoomUtility*)

| Entity | Trường cũ (bỏ) | Cột | Quan hệ mới | Đích | Bội số |
|---|---|---|---|---|---|
| RoomUtilityAccount | `roomId` (PK) | `room_id` | `room` (`@OneToOne @MapsId`) | Room | 0..1 → 1 |
| RoomUtilityAccount | `representativeId` | `representative_id` | `representative` | Student | * → 0..1 |
| RoomUtilityAccount | `proposedRepresentativeId` | `proposed_representative_id` | `proposedRepresentative` | Student | * → 0..1 |
| RoomUtilityAccount | `proposedBy` | `proposed_by` | `proposedBy` | User | * → 0..1 |
| RoomUtilityAccount | `debtConfirmedBy` | `debt_confirmed_by` | `debtConfirmedBy` | User | * → 0..1 |
| RoomUtilityBill | `roomId` ! | `room_id` | `room` | Room | * → 1 |
| RoomUtilityBill | `sepayTransactionId` (Long) | `sepay_transaction_id` | `sepayTransaction` | SepayTransaction | * → 0..1 |
| RoomUtilityBill | `scheduleId` | `schedule_id` | `schedule` | RoomUtilitySchedule | * → 0..1 |
| RoomUtilityBill | `representativeId` | `representative_id` | `representative` | Student | * → 0..1 |
| RoomUtilityBill | `paidBy` | `paid_by` | `payer` | Student | * → 0..1 |
| RoomUtilityBill | `serviceActionBy` | `service_action_by` | `serviceActionBy` | User | * → 0..1 |
| RoomUtilityBill | `cashCollectedBy` | `cash_collected_by` | `cashCollectedBy` | User | * → 0..1 |
| RoomUtilityHandover | `roomId` ! | `room_id` | `room` | Room | * → 1 |
| RoomUtilityHandover | `previousRepresentativeId` | `previous_representative_id` | `previousRepresentative` | Student | * → 0..1 |
| RoomUtilityHandover | `representativeId` ! | `representative_id` | `representative` | Student | * → 1 |
| RoomUtilityHandover | `actorId` ! | `actor_id` | `actor` | User | * → 1 |
| RoomUtilityPaymentAttempt | `billId` ! | `bill_id` | `bill` | RoomUtilityBill | * → 1 |
| RoomUtilityPaymentAttempt | `studentId` ! | `student_id` | `student` | Student | * → 1 |
| RoomUtilityPaymentAttempt | `transactionId` (Long) | `transaction_id` | `transaction` | SepayTransaction | * → 0..1 |
| RoomUtilityReport | `billId` ! | `bill_id` | `bill` | RoomUtilityBill | * → 1 |
| RoomUtilityReport | `roomId` ! | `room_id` | `room` | Room | * → 1 |
| RoomUtilityReport | `reporterId` ! | `reporter_id` | `reporter` | Student | * → 1 |
| RoomUtilityReport | `representativeId` ! | `representative_id` | **Giữ chuỗi ở giai đoạn 1** (mục 5.4) | — | Chụp đại diện, có sentinel `""` |
| RoomUtilityReport | `accusedStudentId` | `accused_student_id` | `accusedStudent` | Student | * → 0..1 |
| RoomUtilityReport | `reviewedBy` | `reviewed_by` | `reviewedBy` | User | * → 0..1 |
| RoomUtilityViolation | `billId` ! | `bill_id` | `bill` | RoomUtilityBill | * → 1 |
| RoomUtilityViolation | `roomId` ! | `room_id` | `room` | Room | * → 1 |
| RoomUtilityViolation | `studentId` ! | `student_id` | `student` | Student | * → 1 |
| RoomUtilityViolation | `reportId` | `report_id` | `report` | RoomUtilityReport | * → 0..1 |
| RoomUtilityViolation | `revokedBy` | `revoked_by` | `revokedBy` | User | * → 0..1 |
| RoomUtilityDisciplineProposal | `billId` ! | `bill_id` | `bill` | RoomUtilityBill | * → 1 |
| RoomUtilityDisciplineProposal | `roomId` ! | `room_id` | `room` | Room | * → 1 |
| RoomUtilityDisciplineProposal | `studentId` | `student_id` | `student` | Student | * → 0..1 |
| RoomUtilityDisciplineProposal | `handledBy` | `handled_by` | `handledBy` | User | * → 0..1 |
| RoomUtilityNotification | `billId` | `bill_id` | `bill` | RoomUtilityBill | * → 0..1 |
| RoomUtilitySchedule | `createdBy` | `created_by` | `creator` | User | * → 0..1 |

### 3.7 IoT

| Entity | Trường cũ (bỏ) | Cột | Quan hệ mới | Đích | Bội số |
|---|---|---|---|---|---|
| IotDevice | `roomId` | `room_id` | `room` | Room | * → 0..1 |
| IotIncident | `roomId` | `room_id` | `room` | Room | * → 0..1 |
| IotIncident | `deviceId` ! | `device_id` | *(giữ chuỗi, xem 5.3)* | IotDevice | * → 0..1 |
| IotIncident | `acknowledgedBy` | `acknowledged_by` | `acknowledgedBy` | User | * → 0..1 |
| IotIncident | `resolvedBy` | `resolved_by` | `resolvedBy` | User | * → 0..1 |
| IotIncident | `verdictBy` | `verdict_by` | `verdictBy` | User | * → 0..1 |

**Giai đoạn 1: 68 quan hệ được map thật**, gồm **20 tới `Student`, 18 tới `User`, 30 tới entity nghiệp vụ khác**. Có **3 dòng giữ chuỗi có chủ đích** trong danh mục: `IotIncident.deviceId`, `RolePermission.grantedBy`, `RoomUtilityReport.representativeId`. So với bản đầu: bổ sung liên kết giao dịch SePay của hóa đơn phòng, hoãn 2 trường có sentinel. Danh mục máy đọc cho kiểm thử ở `src/test/resources/entity-relationships.tsv`.

### 3.8 Quan hệ chỉ thể hiện trên sơ đồ (không có cột để map)

| Nguồn | Đích | Kiểu | Lý do |
|---|---|---|---|
| CampaignTermReminder | CampaignReminderConfiguration | phụ thuộc «use» | Cấu hình đơn lẻ (`daysBefore`), service đọc khi gửi nhắc hạn |
| PermissionConfiguration | RolePermission | phụ thuộc «use» | Cờ khởi tạo quyền mặc định, không có khóa ngoại |

---

## 4. Những trường **không** map và lý do

| Nhóm | Trường | Lý do |
|---|---|---|
| Username/chuỗi kiểm toán hoặc tác nhân hệ thống | `Asset.createdBy/updatedBy`, `AssetMaintenanceRecord.performedBy`, `Bill.createdBy`, `Registration.processedBy`, `RegistrationCampaign.createdBy`, `RegulationDocument.createdBy`, `RoomCheckoutRequest.{processedBy, inspectionScheduledBy, inspectionCompletedBy, refundConfirmedBy, forcedCompletionBy}`, `RoomTransferRequest` (cùng các trường), `SupportMaintenanceRequest.{processedBy, completedBy}`, `UtilityTariffVersion.{createdBy, activatedBy}`, `SepayTransaction.resolvedBy`, **`RolePermission.grantedBy`** | Không phải toàn bộ giá trị đều là `users.id`: có username, `"system"` hoặc `"SYSTEM"`. Response và lịch sử phải giữ đúng chuỗi cũ. |
| Sentinel chưa thể chuẩn hóa khi schema giữ nguyên | `RoomUtilityReport.representativeId` | Có `""` trong cột NOT NULL; hoãn mapping đến migration riêng ở 5.4 |
| Tham chiếu đa hình (một cột trỏ nhiều bảng) | `Bill.sourceId` (+`sourceType`), `RefundLog.requestId` (+`source`), `SepayTransaction.attemptId` | Một cột không thể là khóa ngoại tới nhiều bảng. Phương án tách cột ở mục 8. |
| Danh sách ID lưu TEXT, ngăn cách bằng dấu phẩy | `RoomUtilityBill.memberIds`, `RoomUtilityBill.cashProofIds`, `RoomUtilityNotification.recipientIds`, `RefundLog.proofAttachmentIds` | Là chụp nhanh tại thời điểm phát sinh, phải giữ nguyên để đúng lịch sử |
| `@ElementCollection` ID tệp đính kèm | `*.attachmentIds`, `*.refundProofAttachmentIds`, `*.evidenceAttachmentIds`, `SupportMaintenanceRequest.studentFeedbackAttachmentIds`, `SupportMaintenanceFeedback.attachmentIds` | Có bảng phụ và cột thứ tự riêng. Đổi sang `@ManyToMany` là đổi schema, nằm ở mục 8. |
| Tham chiếu ra ngoài PostgreSQL | `RegulationDocument.aiDocumentId` (MongoDB của AI service), `IotIncident.eventId` (ID sự kiện từ IoT service) | Khác hệ lưu trữ hoặc khác dịch vụ |
| Dữ liệu hồ sơ dạng chuỗi | `Student.{building, floor, roomNumber, bedNumber}` | Thông tin hồ sơ nhập/nhập khẩu, không phải khóa |
| Dữ liệu chụp nhanh | `studentCode`, `studentName`, `roomCode`… trong `RefundLog`, `Bill`, `IotIncident`, `RoomUtility*` | Giữ để đúng lịch sử |
| MongoDB | `AuditLog`, `Notify`, `Announcement` (+ tài liệu nhúng) | Ngoài phạm vi (B5) |

---

## 5. Các trường hợp đặc biệt

### 5.1 `UserPermissionConfiguration`: khóa chính chính là `user_id`
```java
@Id
@Column(name = "user_id", length = 36, nullable = false, updatable = false)
private String userId;

@OneToOne(fetch = FetchType.LAZY, optional = false)
@MapsId
@JoinColumn(name = "user_id", nullable = false, columnDefinition = "varchar(36)",
        foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
@ToString.Exclude @EqualsAndHashCode.Exclude
private User user;
```
Setter `setUser(...)` đồng bộ `userId` ngay, `findById(userId)` không đổi. **Không dùng `repository.save(newConfiguration)` như một upsert mù:** do ID đã có, Spring Data chọn `merge`, và Hibernate 7.4.1 gặp `AssertionFailure: null identifier` khi bản ghi shared-PK này chưa tồn tại.

`AccessControlService` hiện tìm cấu hình theo ID: chưa có thì gán `User` đã load và gọi `EntityManager.persist`; có rồi thì cập nhật entity managed. Mỗi lần lưu đặt lại `configuredAt` để giữ hành vi cập nhật thời gian, kể cả cùng người cấp quyền. API test kiểm tra cả lần cấp đầu tiên, cập nhật lần hai, PK và thời gian cấu hình. Không thêm cột version để xử lý trường hợp này.

Phải khai báo độ dài ở JoinColumn vì chỉ giữ `@Column(length = 36)` trên scalar là chưa đủ với runtime hiện tại.

### 5.2 `RoomUtilityAccount`: khóa chính là `room_id`
Giống 5.1, dùng `@OneToOne @MapsId Room room`, setter đồng bộ `roomId`, JoinColumn giữ `varchar(36)`. Version Java dùng **`Long`**, ban đầu `null`, kèm `@Column(nullable = false)`: Spring Data nhận đúng tài khoản mới dù shared ID đã được gán và gọi `persist`. Hibernate ghi version ban đầu như cũ; cột `bigint NOT NULL` không đổi. Giữ cơ chế optimistic locking và luồng khóa phòng. API test kiểm tra tạo tài khoản lần đầu; test schema vẫn kiểm tra xung đột version khi hai giao dịch bàn giao đồng thời.

`RoomUtilityHandover.room` trỏ trực tiếp `Room`, **không** chuyển cột `room_id` thành điều kiện phải có `RoomUtilityAccount` trong lịch sử. Muốn nối thêm `account` phải có bằng chứng dữ liệu phù hợp và nhu cầu truy vấn riêng.

### 5.3 `IotIncident.deviceId`: giữ dạng chuỗi
- Cột trỏ tới `IotDevice.deviceId`, một khóa nghiệp vụ, **không** phải khóa chính.
- `IotIncidentService` chấp nhận thiết bị chưa đăng ký **trong nhánh `SIMULATED`**; nhánh dữ liệu thật trả HTTP 422. Phải giữ cả hai hành vi.
- Mapping natural key không có bản ghi đích cần xử lý orphan. Dùng `@NotFound(IGNORE)` sẽ ép eager theo Hibernate, nên có thể tăng truy vấn; không khẳng định mọi quan hệ non-PK đều bắt buộc eager chỉ vì non-PK.

**Quyết định:**
- Giữ trường `deviceId` dạng chuỗi.
- Giữ cách lấy thiết bị qua `IotDeviceRepository.findByDeviceId` đang có; không thêm phương thức dư thừa.
- Trên sơ đồ thể hiện quan hệ `IotIncident → IotDevice (deviceId)`.

### 5.4 `RoomUtilityReport.representativeId` đang ghi chuỗi rỗng
- `RoomUtilityReportService` dòng 75 ghi `representative == null ? "" : representative`.
- Cột hiện tại `nullable = false`; đổi sang `null` sẽ làm INSERT thất bại hoặc buộc thay đổi schema. Chỉ thêm accessor trả `""` không giải quyết được lỗi ghi DB.
- **Giai đoạn 1 giữ scalar và dữ liệu cũ**. Accessor `representativeId()` trả nguyên giá trị đang lưu, `accused()` vẫn fallback về giá trị đó khi chưa có `accusedStudent`.
- Muốn map ở pha sau: migration riêng bỏ NOT NULL, kiểm kê/backfill `''` theo nghiệp vụ, rồi mới chuyển sang quan hệ nullable. Giữ đầu ra tương thích bằng accessor và đối chiếu lại truy vấn/logic fallback. Không tự sửa dữ liệu lịch sử trong refactor này.

### 5.5 Tham chiếu tới ID không tồn tại
- Trước đây, ghi một chuỗi ID sai vẫn thành công.
- Các trường đã map cần được kiểm chứng bằng `persist`, `flush`, `clear`, đọc ID, Criteria và `merge` trên Hibernate thực tế; không suy ra hành vi chỉ từ `NO_CONSTRAINT`. Bộ kiểm thử ở mục 9 thực hiện các ca này cho từng dòng.
- Logic mới **không** được gọi phương thức nghiệp vụ trên proxy của một ID chưa được kiểm tra tồn tại; nếu gọi sẽ ném `EntityNotFoundException`. Mọi chỗ trước đây đã kiểm tra tồn tại (`findById(...).orElseThrow(...)`) thì giữ nguyên: cùng exception, cùng thông báo, cùng mã HTTP.

### 5.6 Kiểu `Long` tới `SepayTransaction`
`SepayTransaction.id`, `BillPaymentAttempt.sepayTransactionId`, `RegistrationPaymentAttempt.sepayTransactionId`, **`RoomUtilityBill.sepayTransactionId`** và `RoomUtilityPaymentAttempt.transactionId` đều là `Long`. Giữ nguyên `null`, vòng liên kết giao dịch ↔ lần thanh toán/hóa đơn, INSERT native chống trùng, thứ tự flush và xử lý callback lặp.

### 5.7 `User` xoá mềm
`User` xoá bằng `deletedAt`, bản ghi vẫn còn, nên quan hệ vẫn trỏ được. Không đổi hành vi.

### 5.8 `RolePermission.grantedBy` chứa `SYSTEM`
`PermissionDataInitializer.SYSTEM_ACTOR = "SYSTEM"` và bộ khởi tạo quyền ghi trực tiếp chuỗi này. Không có bằng chứng `SYSTEM` là bản ghi trong `users`. Giữ scalar ở giai đoạn 1; không tạo user giả, không backfill ngầm và không thêm FK cho cột này. Khác với `UserPermission.grantedBy`, cột `RolePermission.grantedBy` chưa phải tham chiếu thuần tới `User`.

### 5.9 `SupportMaintenanceRequest.originCheckInAssetId` trỏ tới Asset
Tên cột dễ gây hiểu nhầm, nhưng `createFromCheckIn(Student, ResidencyRecord, Asset, ...)` ghi `asset.getId()` và các bước nhận/sửa xong dùng `assetService.markUnderMaintenance/markRepairedGood` với chính ID đó. Đích đúng là **`Asset`**, không phải `CheckInAssetEvaluation`. Giữ tên cột và trường response cũ; chỉ sửa kiểu quan hệ và đích kiểm kê orphan. Không đổi ID lịch sử để khớp sơ đồ sai.

---

## 6. Triển khai: thứ tự commit

Mỗi bước là **một commit theo cụm chức năng**. Sau mỗi commit phải đạt toàn bộ mục 9 trước khi sang bước tiếp.

| Bước | Commit | Nội dung |
|---|---|---|
| 0 | (không commit) | **Chụp hiện trạng:** `pg_dump --schema-only` → `schema-before.sql`; chạy bộ hợp đồng API (9.2) và lưu response làm mốc; chạy `\d` các bảng `room_utility_*`, `refund_log`, `sepay_transactions`, `iot_*` để chốt tên cột thật |
| 1 | `test: add API contract and entity mapping tests` | Viết test ở 9.1–9.2 **trước khi** sửa code, chạy xanh trên code hiện tại |
| 2 | `chore(models): exclude JPA relations from Lombok toString/equals` | Thêm `@ToString.Exclude @EqualsAndHashCode.Exclude` cho các quan hệ đang có |
| 3 | `feat(persistence): add EntityReferenceResolver` | Lớp ở 2.2 kèm test đơn vị |
| 4 | `refactor(users): map permission & attachment relations` | Mục 3.1: entity, service phân quyền, `AttachmentService` |
| 5 | `refactor(residency): map registration, residency & check-in relations` | Mục 3.2: entity, service liên quan, JPQL `bed.studentId` (`BedRepository`, `ResidencyRecordRepository`), Criteria trong `ResidencyRecordService`, `StudentResidencyResolver`, `RegistrationRepresentativeService`; sửa comment "không dùng FK vì JOINED" |
| 6 | `refactor(transfer-checkout): map transfer, checkout & refund relations` | Mục 3.3: entity, service, JPQL `RoomCheckoutRequestRepository` |
| 7 | `refactor(billing): map bill & sepay relations` | Mục 3.4: entity, `BillService` (Criteria dòng 118, 224), `SepayWebhookService`, `SepayReconciliationService` (dòng 143–150) |
| 8 | `refactor(maintenance): map support maintenance relations` | Mục 3.5 |
| 9 | `refactor(room-utility): map room utility relations` | Mục 3.6, kèm 5.2, 5.4: **9** entity `RoomUtility*`, `RoomUtilityService`, `service/roomutility/*`; giữ sentinel của báo cáo |
| 10 | `refactor(iot): map iot relations` | Mục 3.7, kèm 5.3 |
| 11 | `docs: update class diagram and relationship plan` | Cập nhật sơ đồ và trạng thái các dòng ở mục 3 |

**Khuôn sửa cho mỗi trường trong một commit:**
1. **Entity:** thay trường chuỗi bằng quan hệ (mẫu 2.1); thêm accessor `xxxId()`; thêm Exclude.
2. **Ghi:** sửa mọi `setXxxId(id)` thành `setXxx(references.xxx(id))`, hoặc gán thẳng entity đã load sẵn. Trình biên dịch chỉ ra hết các chỗ này.
3. **Đọc:** sửa mọi `getXxxId()` của entity thành `xxxId()`. Trình biên dịch chỉ ra hết. Getter cùng tên trên DTO/record request **không** đổi.
4. **Truy vấn:** JPQL `x.xxxId` → `x.xxx.id`; Criteria `get("xxxId")` → `get("xxx").get("id")`. Phải tìm bằng grep vì trình biên dịch không bắt được.
5. **Mapper:** đổi sang `entity.xxxId()`. Tên trường trong DTO response giữ nguyên.
6. **Builder/constructor:** sửa các lời gọi `.studentId(...)` của Lombok `@Builder` (nếu có) theo bước 2.
7. Giữ nguyên hợp đồng controller/DTO; chỉ sửa lời gọi entity trong thân hàm. Rà cả response factory đang nằm ngay trong `dto/` và lookup thiết bị trong `ServerIotTelemetryController`.

---

## 7. Giai đoạn 2: làm sạch dữ liệu và bật khóa ngoại

Giai đoạn này đổi schema (thêm FK) nhưng không đổi đầu vào/đầu ra API.

1. **Sao lưu:** `pg_dump` toàn bộ DB.
2. **Tìm dữ liệu mồ côi** cho từng quan hệ ở mục 3. Viết thành `src/main/resources/database/relationship_orphans_check.sql`, ví dụ:
   ```sql
   -- bills.student_id phải tồn tại trong students.user_id
   SELECT b.id, b.student_id
   FROM bills b LEFT JOIN students s ON s.user_id = b.student_id
   WHERE b.student_id IS NOT NULL AND s.user_id IS NULL;
   ```
   Script kiểm kê đọc ở `src/main/resources/database/relationship_orphans_check.sql` gồm **68** cặp đã map. Các trường hoãn không được âm thầm thêm FK.
3. **Xử lý dòng mồ côi** theo nghiệp vụ, ghi trong `relationship_orphans_fix.sql`:
   - Dù nullable hay NOT NULL, phải quyết định theo nghiệp vụ và khả năng tra cứu lịch sử; không mặc định xóa liên kết hoặc xóa bản ghi.
   - `room_utility_report.representative_id = ''` chỉ đổi sau migration nullability riêng ở 5.4.
4. **Bật ràng buộc:** viết migration có tên constraint rõ ràng cho từng quan hệ đã sạch và kiểm tra trên bản sao PostgreSQL. Không dựa vào việc khởi động ứng dụng với `ddl-auto=update` để chứng nhận đã thêm FK thành công. Đồng bộ annotation sau khi migration được kiểm chứng; schema chỉ được chênh các constraint đã dự kiến.
5. **Kiểm tra lại các luồng ghi:**
   - Có FK thì ghi một ID không tồn tại sẽ lỗi ở DB, khác với trước đây.
   - Với mọi chỗ ghi nhận ID từ request **mà chưa kiểm tra tồn tại**, phải giữ `NO_CONSTRAINT` cho quan hệ đó, **hoặc** chứng minh bằng test rằng ID luôn đến từ dữ liệu đã có (ví dụ ID của người đang đăng nhập). Mục đích là đầu ra lỗi không đổi (B2).
6. **Kiểm tra luồng xoá:**
   - FK sẽ chặn xoá cứng `Room`, `Bed`, `Bill`, `RoomUtilityBill`, `RegistrationCampaign`, `IotDevice` khi còn bản ghi tham chiếu.
   - Rà các lời gọi `delete…`/`deleteBy…`, ví dụ `deleteByCampaignId` (2 chỗ), để đảm bảo xoá con trước cha như hiện tại. Nếu không đảm bảo được, giữ `NO_CONSTRAINT`.
7. **Rollback:** khôi phục bản sao lưu, hoặc `ALTER TABLE … DROP CONSTRAINT …` rồi trả `NO_CONSTRAINT` về trong code.

---

## 8. Giai đoạn 3 (tuỳ chọn): các tham chiếu còn lại

Chỉ làm khi cần; vẫn giữ B1–B3.

- **Tham chiếu đa hình:**
  - Tách `Bill.sourceId` thành 3 cột nullable `support_maintenance_request_id`, `room_checkout_request_id`, `room_transfer_request_id`, mỗi cột một `@ManyToOne`.
  - Tách tương tự cho `RefundLog.requestId` và `SepayTransaction.attemptId`.
  - Migrate dữ liệu theo `sourceType`/`source`.
  - Accessor `sourceId()` trả về cột phù hợp để response giữ nguyên.
  - Giữ cột cũ đến khi đối chiếu xong.
- **Tệp đính kèm:** đổi các `@ElementCollection` ID sang `@ManyToMany Attachment` trên đúng bảng phụ hiện có. Phải giữ cột thứ tự và hành vi xoá.
- **Tối ưu truy vấn:** dùng `JOIN FETCH` / `@EntityGraph` ở những chỗ đang gọi repository nhiều lần để lấy tên hoặc mã sinh viên từ ID. Kết quả không đổi, chỉ giảm truy vấn.

---

## 9. Kiểm thử và tiêu chí nghiệm thu

### 9.1 Test mapping (H2 trong bộ nhớ, Hibernate thật)
Đã bổ sung `models/EntityRelationshipMappingTests.java`, đăng ký đủ 53 entity, không nạp Spring context, `.env`, PostgreSQL hoặc MongoDB:
1. Mỗi quan hệ trong danh mục hiện tại 76 dòng: lưu nguồn/đích, `flush()` + `clear()`, load lại nguồn, kiểm tra accessor ID, proxy LAZY và load đích.
2. Đo SQL quanh `getReference` và accessor: không phát sinh SELECT để lấy ID.
3. Mỗi quan hệ có ca ID không tồn tại: `getReference` không SELECT; FK thật từ chối ghi dữ liệu mồ côi. Đây là thay đổi có chủ đích của mục 16 so với giai đoạn 1.
4. Khởi tạo toàn bộ JPA repository qua `JpaRepositoryFactory` để kiểm tra derived query và JPQL, gồm alias trong subquery.
5. Test riêng `UserPermissionConfiguration` cập nhật qua shared PK/merge; test sẵn có kiểm tra optimistic locking tài khoản phòng.
6. Đại diện trống chuyển sang FK null nhưng accessor API vẫn trả `""`; giá trị kiểm toán `SYSTEM` giữ nguyên ở cột scalar cũ, tham chiếu người cấp riêng để null.
7. Kiểm tra `null`/blank của resolver, đọc ID trên entity detach, `toString`/`hashCode` của Bill không dereference quan hệ.
8. Thực thi Specification SePay thật với 3 loại thanh toán, các liên kết còn lại bằng `null`, tìm theo code và ID từng loại.
9. Thực thi các Specification lưu trú, hồ sơ theo niên khóa/tên sinh viên, hóa đơn cá nhân/quản lý và đại diện đăng ký; thực thi `StudentResidencyResolver.resolve` và hai truy vấn dashboard bị ảnh hưởng, thay vì chỉ kiểm tra các interface repository.

Bổ sung: kiểm tra đủ 53 entity có annotation quan hệ trực tiếp hoặc kế thừa; 5 collection chiều ngược đọc được entity con, LAZY, `toString`/`hashCode` không phát SQL và không cascade/orphanRemoval.

`support/EntityReferenceFixtures` chỉ tạo object ID cho **unit test**. Test schema/persistence phải dùng `Session.getReference`, không dùng object giả vì Hibernate có thể coi nó là transient. Các test schema hoàn tiền/điện nước đã đăng ký đủ graph entity mới.

Các ca trên thực thi những đường Criteria bị đổi. Bộ snapshot HTTP đầy đủ và dữ liệu PostgreSQL thật vẫn cần đối chiếu riêng theo 9.2; không coi compile hoặc test dữ liệu mẫu là bằng chứng tương thích cho mọi input.

### 9.2 Test hợp đồng API (bắt buộc cho B1, B2)
- Đã bổ sung `EntityRelationshipApiTests`: **16 test** chạy MockMvc qua JWT filter, method security, controller, service và JPA thật trên PostgreSQL Docker. Không bọc HTTP test trong transaction test, để phát hiện lỗi LAZY sau khi transaction service kết thúc.
- Phạm vi đã thực thi: hóa đơn cá nhân/quản lý; đăng ký; lưu trú theo tài khoản và niên khóa; chuyển/trả phòng; nguồn Asset/hóa đơn của bảo trì; điện nước, báo cáo và bàn giao đại diện; IoT; lần đầu tạo tài khoản phòng; lần đầu/cập nhật cấu hình quyền nhân viên; webhook SePay có chữ ký và callback gửi lặp. Gồm HTTP 400/401/403/404, sai vai trò, thiếu quyền và đọc dữ liệu của sinh viên khác.
- `RelationshipApiTestSupport.DatabaseGuard` chặn URL ngoài DB test trước khi khởi tạo JPA; cấu hình test dùng `spring.config.location` riêng, không import `.env`, không chạy seed SQL và không bật scheduler. MongoDB, email, Cloudinary, AI và IoT bên ngoài được giả lập; JWT/security và nghiệp vụ PostgreSQL vẫn chạy thật.
- `SmartDormitoryManagementSystemServerApplicationTests` đã chuyển sang cấu hình/fixture cô lập này; không còn cần loại lớp đó khỏi lượt chạy toàn bộ test.
- Những yêu cầu so sánh snapshot HTTP đầy đủ dưới đây vẫn là bước nghiệm thu bổ sung; không đồng nhất kiểm thử các đường đã chọn với việc thử mọi endpoint/input của toàn hệ thống.
- Dùng `@SpringBootTest` + `MockMvc` trên H2 với dữ liệu mẫu cố định. Cho mỗi endpoint của các nhóm dưới đây, lưu response JSON trên **code hiện tại** làm mốc (bước 1, mục 6), rồi so sánh sau mỗi commit:
  - Đăng ký và đợt đăng ký.
  - Nhận phòng, chuyển phòng, trả phòng, hoàn tiền.
  - Hóa đơn và thanh toán SePay (gồm webhook `SepayWebhookService` và đối soát).
  - Sửa chữa bảo trì.
  - Điện nước theo phòng (phát hành, báo cáo, vi phạm, kỷ luật, bàn giao đại diện, thanh toán tiền mặt).
  - IoT (danh sách và chi tiết sự cố, xác nhận, xử lý, phán định).
  - Phân quyền.
  - Hồ sơ lưu trú sinh viên.
- Gồm cả **ca lỗi** (ID không tồn tại, không đủ quyền, trạng thái sai): cùng mã HTTP, cùng thông báo.
- **Tiêu chí:** JSON giống hệt, chỉ bỏ qua các trường thời gian sinh mới và ID sinh ngẫu nhiên.
- Bổ sung: chạy bộ Postman trong `postman/` trên môi trường thử với bản sao DB thật, so sánh với mốc ở bước 0.

### 9.3 Schema
- `EntityRelationshipSchemaTests` đối chiếu metadata H2 của toàn bộ graph với `src/test/resources/entity-relationships-schema.txt`, được chụp **trước refactor**: tên/kiểu/độ dài/nullability cột, PK, FK và các cột index/unique index. Mốc không được tự cập nhật để làm test xanh.
- Giai đoạn 1 trên PostgreSQL: chuẩn hóa phần nhiễu của `pg_dump --schema-only`, phần schema liên quan phải **không đổi**. Không cột mới, không FK mới; giữ cả độ dài, NOT NULL, index/unique và default. H2 xanh **không thay thế** đối chiếu PostgreSQL.
- Giai đoạn 2: chỉ chênh các FK đã chủ động bật.
- `EntityRelationshipPostgresUpgradeTests` dựng schema từ 53 entity cũ ở `a4265d8`, nạp 70 dòng dữ liệu mẫu gồm username cũ, người dùng đã mất, sentinel `SYSTEM` và đại diện trống. Chạy **migration SQL tạo đầy đủ FK**, rồi khởi động ORM bằng `validate`; không nhờ Hibernate `update` tạo constraint.
- Kiểm tra migration chạy lặp được; ID mồ côi làm toàn bộ transaction rollback, dữ liệu không bị sửa một phần. Kiểm tra toàn bộ giá trị cũ giữ nguyên, trừ sentinel đại diện `""` chuyển thành null đã nêu; API vẫn trả chuỗi rỗng như cũ.
- Kết quả cần đạt: 67 bảng, 70 dòng mẫu giữ nguyên và thêm 1 snapshot DEFAULT kỹ thuật, 148 constraint FK thật, 0 bảng đứng riêng và 1 thành phần liên thông. Script SELECT kiểm kê đủ 148 FK không trả orphan.
- Mốc schema giai đoạn 1 có trong Git tại `9f8fcb0:src/test/resources/entity-relationships-schema.txt`; file snapshot cũ riêng đã được dọn vì không còn test nào sử dụng. Mốc hiện tại ở `entity-relationships-schema.txt` đã duyệt phần chênh: 7 cột mới, 1 thay đổi nullability và các FK/index tương ứng. Không đổi PK, không đổi/xóa cột cũ.

### 9.4 Hiệu năng
- Bật tạm `spring.jpa.properties.hibernate.generate_statistics=true` trên môi trường thử.
- Đo số câu SQL của các API danh sách lớn (hóa đơn, sự cố IoT, báo cáo điện nước, hồ sơ lưu trú) trước và sau.
- **Tiêu chí:** số câu SQL không tăng. Đây là lý do dùng `getReference` khi ghi và `xxxId()` khi đọc.

### 9.5 Nghiệp vụ end-to-end trên FE
Kiểm thử tay, không sửa FE:
- Đăng ký → thanh toán QR → duyệt → nhận phòng.
- Chuyển phòng có kiểm tra tài sản và hoàn chênh lệch.
- Trả phòng có quyết toán.
- Tạo yêu cầu sửa chữa → phát sinh hóa đơn → thanh toán.
- Phát hành hóa đơn điện nước → báo cáo → vi phạm → đề xuất kỷ luật.
- Thiết bị IoT gửi cảnh báo → xác nhận → xử lý.
- Cấp và thu hồi quyền.

### 9.6 Build
- Biên dịch: `.\mvnw.cmd -o -q -DskipTests compile`.
- Chạy toàn bộ với PostgreSQL Docker: **`.\scripts\Test-EntityRelationships.ps1 -Offline -Port 15483`**. Cần Docker Desktop đang chạy và dependency Maven đã cache; bỏ `-Offline` nếu cần tải dependency.
- Script dựng project Compose `sdms-relationship-retest`, chỉ publish loopback (lượt này dùng `127.0.0.1:15483`; cổng mặc định 55483 bị Windows chặn trên máy hiện tại), dùng `mapping_api_test` và `mapping_upgrade_test`. Nó dùng file môi trường trống riêng, không dùng volume triển khai, và dọn container/network test khi kết thúc. Có thể dùng `-Port <cổng>` hoặc `-KeepDatabase` để giữ DB test phục vụ kiểm tra.
- Môi trường Windows này cần truyền `-javaagent` Byte Buddy qua `-DargLine` để tránh cơ chế Mockito tự attach bị treo. Đây là tham số chạy test cục bộ, không thêm vào runtime ứng dụng.
- Script tự tìm Byte Buddy agent trong Maven cache và truyền cấu hình test. Chạy `mvnw test` mặc định dùng H2 cho API và bỏ qua hai ca chỉ dành cho PostgreSQL; để kiểm đủ thì dùng script Docker.

---

## 10. Rủi ro và cách giảm thiểu

| Rủi ro | Mức | Giảm thiểu |
|---|---|---|
| Criteria dùng chuỗi `get("studentId")` lỗi lúc chạy | Cao | Danh sách 18 lần xuất hiện ở mục 1; thực thi test ở 9.1–9.2 |
| Spring Data hiểu nhầm thuộc tính khi entity có getter `getStudentId()` | Cao | Accessor đặt tên `studentId()`; kiểm tra lúc khởi động (9.6) |
| `LazyInitializationException` do `toString()/equals()` của Lombok | Cao nếu bỏ sót | Bước 2 + quy tắc 4 ở mục 2.1 |
| INSERT lỗi vì đổi sentinel `""` thành `null` trong cột NOT NULL | Cao | Giữ scalar ở 5.4; migration riêng trước khi map |
| Đọc thuộc tính trên proxy của ID không tồn tại | Trung bình | Quy tắc 5.5; chỉ đọc qua `xxxId()` nếu chưa kiểm tra tồn tại |
| `ddl-auto=update` tự tạo FK, lỗi với dữ liệu mồ côi | Cao nếu quên | `NO_CONSTRAINT` ở giai đoạn 1; giai đoạn 2 làm sạch trước khi bật |
| Mã lỗi đổi khi bật FK (DB từ chối ghi) | Trung bình (giai đoạn 2) | Mục 7.5 |
| Truy vấn tăng (N+1, eager) | Trung bình | LAZY + `getReference` + `xxxId()`; đo ở 9.4; giữ chuỗi cho 5.3 |
| Tên cột thực tế khác quy ước | Trung bình ở bảng `room_utility_*` | Bước 0 kiểm tra `\d`; 9.3 phát hiện cột sinh ngoài ý muốn |
| `@MapsId` làm đổi độ dài PK dù scalar còn `length = 36` | Cao | Khai báo độ dài JoinColumn; snapshot schema 9.3; test merge 9.1 |
| `save()` chọn merge cho shared ID mới, trả 500 ở API lần đầu | Cao | Persist rõ ràng cấu hình quyền mới; version `Long` cho tài khoản phòng; API regression 9.2 |
| Alias trong JPQL subquery bị bỏ sót | Cao | Khởi tạo tất cả repository trong 9.1; không chỉ tìm alias `r` |
| Implicit join trong OR làm mất giao dịch có quan hệ null | Cao | Test Specification SePay thật ở 9.1 |
| `RolePermission.grantedBy` chứa `SYSTEM` | Cao nếu bật FK | Giữ chuỗi ở 5.8; không tạo user giả |
| FK mới chặn xoá cứng | Trung bình (giai đoạn 2) | Mục 7.6 |

---

## 11. Ảnh hưởng tới FE

**Việc map entity không yêu cầu FE đổi hợp đồng:**
- Cùng response JSON, gồm các trường `studentId`, `billId`, `roomId`… với giá trị như cũ.
- Cùng mã lỗi và thông báo lỗi; ID vẫn gửi dạng chuỗi.
- Kiểm chứng bằng test hợp đồng 9.2 và kiểm thử end-to-end 9.5.

**Riêng việc đổi GET → POST (mục 15) bắt buộc FE đổi lời gọi**, và đã được cập nhật cùng đợt:
- Web: 12 file `features/*/api/*.api.ts` + helper `filterBody()` trong `common/utils/search-body.ts`.
- Mobile: 7 file trong `src/services`.
- Bản FE cũ gọi GET sẽ nhận 404 hoặc 405, vì vậy phải deploy server và FE cùng lúc.

---

## 12. Cập nhật tài liệu và sơ đồ

- Sơ đồ lớp Figma (`CD-ENTITIES`):
  - Bổ sung các quan hệ tới `User` (người thực hiện) và các quan hệ tới `Student` trong nhóm điện nước ở mục 3 mà sơ đồ hiện chưa có.
  - Sửa cạnh `SupportMaintenanceRequest.originCheckInAsset` tới `Asset`; thể hiện đúng `Bed.student`, shared PK và `RoomUtilityHandover.room`.
  - Giữ hai phụ thuộc «use» ở mục 3.8.
  - Ghi chú `IotIncident → IotDevice` là tham chiếu theo mã thiết bị (5.3).
- Các trường ở mục 4 được ghi chú trên sơ đồ là "tham chiếu dạng ID có chủ đích" (kiểm toán, đa hình, chụp nhanh, ngoài PostgreSQL).
- MongoDB tiếp tục là khu riêng trên sơ đồ, không nối sang PostgreSQL.

Tài liệu kỹ thuật đối chiếu: [Spring Data property expressions](https://docs.spring.io/spring-data/jpa/reference/repositories/query-methods-details.html), [Spring Data: nhận diện entity mới qua version/ID](https://docs.spring.io/spring-data/jpa/reference/3.5/jpa/entity-persistence.html), [Spring Boot: khởi tạo dữ liệu và schema](https://docs.spring.io/spring-boot/how-to/data-initialization.html), [Hibernate: proxy và getReference](https://docs.hibernate.org/orm/7.1/introduction/html_single/), [Hibernate: NotFound và eager fetching](https://docs.jboss.org/hibernate/orm/7.0/userguide/html_single/Hibernate_User_Guide.html#associations-not-found). Hành vi quyết định nghiệm thu vẫn là runtime 7.4.1.Final của dự án và bộ test thực tế.

## 13. Trạng thái local hiện tại trên `main`

| Hạng mục | Trạng thái |
|---|---|
| Mapping trực tiếp trong entity | 53 entity đều khai báo/kế thừa quan hệ JPA; 76 quan hệ phía giữ FK trong danh mục test, thêm 5 collection chiều ngược |
| Toàn bộ bảng PostgreSQL | 67 bảng, 148 FK thật, 0 bảng đứng riêng, 1 mạng liên thông |
| Gom service | Từ 72 xuống 66 class `@Service`; bỏ 6 service riêng, chuyển logic vào service cùng đối tượng ở mục 17 |
| Hợp đồng API | Mốc trước khi gom gồm 267 khai báo endpoint và 2.041 trường DTO; test so sánh method/path, kiểu request/response, annotation quyền/validation |
| Regression nghiệp vụ/API | 16 API test cũ + 8 test cho service đã gom và xóa phòng với FK; 3 application smoke test vẫn chạy |
| Nâng cấp dữ liệu | Migration transaction, có preflight orphan và tạo đủ FK; test PostgreSQL giữ 67 bảng/70 dòng mẫu, kiểm tra chạy lặp và rollback; thêm 1 snapshot DEFAULT nội bộ |
| Bộ test Docker | Kết quả lượt cuối được ghi ở mục 17.3 và Surefire |
| DB triển khai / FE E2E | Supabase đã migration: 67 bảng, 148 FK validated, 7 cột mới, 0 orphan; Hibernate validate và đọc 53 entity thành công. Chưa deploy bản backend mới hoặc chạy FE E2E đầy đủ |

Script kiểm kê chỉ đọc: `src/main/resources/database/relationship_orphans_check.sql` (148 FK, chạy sau migration). Script chuyển đổi: `scripts/migrate-connect-all-tables.sql`. Chưa commit/push hoặc deploy bản backend mới. Migration DB đã thực hiện như mục 18.

## 14. Deploy lại và giữ dữ liệu hiện có

> **Đối với bản local mới ở mục 16:** phải chạy migration kết nối bảng trước khi dùng `validate`. Hướng dẫn “giai đoạn 1 không cần migration” dưới đây là lịch sử. Không cần xóa DB hoặc chạy lại seed cho thay đổi mới này. Các thao tác Supabase được ghi ở 14.1–14.2 là lịch sử có sẵn, không phải thao tác đã thực hiện trong lượt sửa local hiện tại.

**Không cần xóa DB, truncate bảng hay chạy lại seed để áp dụng giai đoạn 1.** Mapping mới tiếp tục dùng đúng các cột ID cũ; không thêm FK trong giai đoạn này. Kiểm thử nâng cấp ở 9.3 xác nhận trên schema cũ tái dựng rằng dữ liệu và schema giữ nguyên khi khởi động bản mới.

Với DB đã có đủ schema, cấu hình môi trường deploy:

```dotenv
JPA_DDL_AUTO=validate
SQL_INIT_MODE=never
```

`validate` kiểm tra schema khi khởi động; `never` tắt việc chạy SQL khởi tạo. Đây là cấu hình nên đặt rõ vì `application.properties` hiện mặc định lần lượt là `update` và `never`. SQL seed chỉ nạp khi chủ động bật `always`. Không đổi mặc định chung trong đợt refactor này vì môi trường dựng DB mới còn cần quy trình khởi tạo riêng.

Trình tự áp dụng:

1. Sao lưu DB đang dùng và thử bản build mới trên bản sao đó; kiểm tra `DB_URL` vẫn trỏ đúng DB cần giữ. Không dùng `create`/`create-drop` trên DB có dữ liệu cần giữ; không xóa volume DB khi dựng lại container ứng dụng.
2. Trên bản sao, chạy script **chỉ đọc** `relationship_orphans_check.sql`; ghi nhận các ID mồ côi và sentinel, giữ lịch sử theo mục 7. Giai đoạn 1 không yêu cầu xóa dữ liệu mồ côi để bật ứng dụng.
3. Khởi động với `validate`/`never`, kiểm tra log và thử các luồng API chính. Nếu báo thiếu bảng/cột hoặc sai kiểu, đối chiếu schema thực tế và chuẩn bị migration giữ dữ liệu; không reset DB để bỏ qua lỗi.
4. Sau khi bản sao và smoke test đạt, deploy cùng cấu hình trên DB hiện có. Giữ bản sao lưu và bản build trước đó để phục hồi nếu cần.

### 14.1 Deploy lên Supabase, chỉ giữ dữ liệu gốc

> **Không dùng nữa.** Phương án này đã được thay bằng 14.2, và script `reset-keep-master-data.sql` đã bị xoá. Danh sách 21 bảng dưới đây vẫn là phạm vi của `seed_current.sql`.

Script (đã xoá) xoá dữ liệu phát sinh và **chỉ giữ** 21 bảng:
- **Nội quy, chat AI:** `regulation_categories`, `regulation_documents`, `chat_ai_configurations`, `chat_ai_data_sources`, `chat_ai_quick_questions`.
- **Tệp, thiết bị:** `attachments`, `iot_devices`.
- **Cơ sở vật chất:** `buildings`, `floors`, `rooms`, `beds`, `assets`.
- **Tài khoản, quyền:** `users`, `students`, `student_emergency_contacts`, `employees`, `password_reset_requests`, `role_permissions`, `permission_configurations`, `user_permissions`, `user_permission_configurations`.

46 bảng còn lại bị xoá dữ liệu, cấu trúc bảng giữ nguyên. Danh sách xoá gồm cả cấu hình đợt đăng ký, bảng giá điện nước, lịch chốt và nhắc hạn, cùng `refresh_tokens` (người dùng phải đăng nhập lại). Giường và hồ sơ sinh viên được đặt lại chỗ ở về trống.

Cơ chế an toàn:
- Toàn bộ chạy trong một transaction.
- Không dùng `CASCADE`.
- Thiếu bảng cần giữ (ví dụ trỏ nhầm database) thì dừng và không xoá gì.
- Bảng lạ trong schema `public` chỉ được liệt kê, không bị đụng.

Kiểm chứng trên PostgreSQL dùng một lần (schema cũ + dữ liệu mẫu):
- 75 dòng trước, 25 dòng sau. Mọi bảng giữ có đúng số dòng như trước, mọi bảng khác về 0.
- Thử trường hợp thiếu bảng cần giữ: script dừng, dữ liệu không đổi.

Sau khi chạy:
- Lịch chốt điện nước và nhắc hạn đợt đăng ký tự dùng giá trị mặc định (nhắc trước 14/30/45 ngày); cấu hình chat AI vẫn còn.
- Bảng giá điện nước và đợt đăng ký **phải tạo lại** trước khi phát hành hóa đơn điện nước hoặc mở đăng ký.

### 14.2 Tạo lại DB trắng trên Supabase (phương án đã chọn)

**Không dùng `create-drop`.** Chế độ này xoá toàn bộ bảng mỗi lần ứng dụng khởi động **và khi tắt**, nên mỗi lần deploy hay restart đều mất dữ liệu. `update` (mặc định của profile `prod`) tự tạo đủ bảng khi DB trống và về sau không xoá gì.

1. **Backup** DB hiện tại (Supabase Dashboard → Database → Backups, hoặc `pg_dump` qua cổng 5432 direct).
2. **Dừng backend.** Xoá hẳn 67 bảng SDMS trong `public` bằng `DROP TABLE IF EXISTS <67 bảng> CASCADE` trong một transaction, không đụng `auth`/`storage`. Script `drop-sdms-tables.sql` đã dùng ngày 26/10/2026 rồi **bị xoá khỏi repo**, để tránh chạy nhầm lên DB đang dùng. Cần làm lại thì sinh lại danh sách bảng từ `src/test/resources/entity-relationships-legacy-postgres.sql`.
3. **Khởi động lần đầu** với seed xuất từ dữ liệu hiện có:
   ```dotenv
   SPRING_PROFILES_ACTIVE=prod
   JPA_DDL_AUTO=update
   SQL_INIT_MODE=always
   SQL_INIT_DATA_LOCATIONS=classpath:database/seed_current.sql,classpath:database/seed_relationship_defaults.sql
   ```
   Hibernate tạo bảng, rồi Spring nạp seed sau khi có bảng (`defer-datasource-initialization=true`).

   **`seed_current.sql`** được xuất từ Supabase ngày 2026-10-26 bằng `pg_dump --data-only`, chỉ đọc, gồm 1.197 dòng của 21 bảng ở 14.1:
   - 234 user (232 sinh viên, 2 nhân viên/admin) và 420 liên hệ khẩn cấp.
   - 4 tòa, 9 tầng, 30 phòng, 118 giường, 16 tài sản, 30 thiết bị IoT.
   - 9 danh mục và 13 văn bản nội quy, 27 tệp đính kèm, cấu hình chat AI, 35 quyền theo vai trò cùng hai cấu hình RBAC (nên `PermissionDataInitializer` không tạo trùng).
   - Chỉ giữ các câu `INSERT … ON CONFLICT DO NOTHING`. Đã bỏ `\restrict` và các lệnh `SET`/`set_config` của pg_dump, vì chúng làm hỏng trình chạy seed của Spring và đổi `search_path` của kết nối trong pool.
   - 3 giường đang gán sinh viên được đặt về trống, vì DB mới không có đơn đăng ký hay hồ sơ lưu trú.

   File chứa **dữ liệu cá nhân thật và mật khẩu đã băm** nên nằm trong `.gitignore`. Nó vẫn được đóng vào image vì Dockerfile copy `src/`, nhưng phải có sẵn trên máy build. Không đặt biến `SQL_INIT_DATA_LOCATIONS` thì vẫn dùng seed giả lập (`seed.sql` + `seed_facilities.sql`) như trước.

   Kiểm chứng: khởi động bản mới trên PostgreSQL trống với `update` + seed này cho kết quả 21 bảng khớp đúng số dòng trên Supabase, 72 khóa ngoại Hibernate tạo không bị vi phạm, `search_path` bình thường, và JPA đọc được user, phòng, giường, thiết bị IoT.
4. **Ngay sau lần khởi động đầu thành công**, đổi `SQL_INIT_MODE=never` rồi restart. Nếu để `always`, seed chạy lại ở mỗi lần khởi động:
   - Với `seed_current.sql`, phần cuối **đặt lại chỗ ở**, nên xoá gán giường của sinh viên đã nhận phòng sau khi deploy.
   - Với seed giả lập, sinh viên mẫu bị ghi đè và liên hệ khẩn cấp của họ bị xoá rồi tạo lại. Có thể giữ `update`, hoặc đổi sang `validate` khi schema đã ổn định.
5. Tạo đợt đăng ký và bảng giá điện nước trong trang quản lý. Lịch chốt điện nước, nhắc hạn và cấu hình chat AI có giá trị mặc định.

Kiểm chứng trên PostgreSQL dùng một lần:
- Script xoá đủ 67 bảng và giữ nguyên bảng không thuộc SDMS.
- Trên schema mới, hai file seed tạo được `admin` (ADMIN) và dữ liệu mẫu như trên.

**Đã thực hiện ngày 26/10/2026, chạy backend từ máy local:**
- Backup schema `public` của Supabase: `db-backups/supabase-public-before-recreate-20261026-2013.dump` (dạng custom, khôi phục bằng `pg_restore`).
- Chạy `drop-sdms-tables.sql` (đã xoá khỏi repo sau khi dùng), rồi chạy backend local với `update` + `always` + `seed_current.sql`.
- Kết quả trên Supabase: 67 bảng, 72 khóa ngoại, 21 bảng seed khớp đúng số dòng.
- Khởi động lại với `validate` + `never` thành công, log không có lỗi.
- `.env` local đã đổi từ `create-drop` sang `validate`; `SQL_INIT_MODE=never`.

**Deploy DB hiện có:** `SPRING_PROFILES_ACTIVE=prod`, `JPA_DDL_AUTO=validate`, `SQL_INIT_MODE=never`. Cấu hình seed 21 bảng cho lần dựng DB trống hiện theo mục 18; `.env` đã ghim `SQL_INIT_DATA_LOCATIONS=classpath:database/seed_current.sql`.

Phương án 14.1 (giữ 21 bảng) không dùng nữa; script của nó đã bị xoá. Các seed (`seed.sql`, `seed_facilities.sql`, `seed_current.sql`) được giữ để dựng lại DB khi cần.

Giới hạn kiểm chứng: 721 dòng là **dữ liệu mẫu do test tạo**, không phải dữ liệu DB triển khai. Lượt kiểm tra không truy cập DB thật và chưa chạy FE E2E hoặc kết nối thanh toán/email/AI/IoT bên ngoài. Các bước bật FK, sửa orphan, chuyển sentinel và tách tham chiếu đa hình vẫn là migration riêng của giai đoạn sau.

## 15. Đổi các API đọc dữ liệu từ GET sang POST

**Lý do:** đồng nhất với khoảng 200 API đã dùng POST + body JSON của dự án. Sau thay đổi, server không còn `@GetMapping` nào. `GET /actuator/health` (healthcheck của Docker/deploy, do Spring Actuator cung cấp) không phải API nghiệp vụ nên giữ nguyên.

### 15.1 Quy ước

| Loại GET cũ | POST mới | Body |
|---|---|---|
| Danh sách có query string `?page=&size=&…` | `<đường dẫn cũ>/search` | Cùng tên trường bộ lọc như query cũ; `page`/`size` kiểu `Integer`, vắng mặt thì mặc định 0/10 như `defaultValue` cũ |
| Chi tiết `/{id}` | `<danh sách>/detail` (sự cố IoT dùng `/details` đã có) | `IdRequest` `{ "id": "…" }`, `@NotBlank` |
| Hành động phụ `/{id}/asset-checklist`, `/{id}/refund-preview`, `/{id}/price-preview` | `<danh sách>/asset-checklist` … | `{ "id": "…" }` |
| Đọc "của tôi" không tham số | Giữ đường dẫn, đổi method (trừ `/student/registrations` vì POST đó là tạo mới → `/mine`) | Không cần body |
| GET đã có bản POST gọi cùng service | Xoá GET, giữ POST | Như POST hiện có |

- Body danh sách là `record` trong package `dto/<module>` (`BillSearchRequest`, `RoomTransferRequestSearchRequest`…; danh sách chỉ phân trang dùng `dto/common/PageQueryRequest`). Mỗi record có compact constructor gán mặc định và `defaults()` cho trường hợp không gửi body.
- `@PreAuthorize`, service được gọi và tham số truyền xuống service giữ nguyên từng dòng.
- Giá trị enum sai (`status` của nội quy, sự cố IoT): trước đây và hiện tại đều trả 500, vì cả `MethodArgumentTypeMismatchException` lẫn `HttpMessageNotReadableException` đều rơi vào handler chung. Không đổi hành vi.
- `GlobalExceptionHandler` thêm nhánh `HttpRequestMethodNotSupportedException` → **405**. Trước đây gọi sai method rơi vào handler chung và trả 500 "Lỗi hệ thống"; giờ FE bản cũ gọi GET sẽ nhận 405 rõ ràng.

### 15.2 Bảng ánh xạ

| Controller | GET cũ | POST mới |
|---|---|---|
| BillController | `/management/bills?page&size&studentId&status&billType&keyword` | `/management/bills/search` |
| | `/management/bills/{id}` | `/management/bills/detail` |
| EmployeeController | `/management/employees?page&size` | `/management/employees/search` |
| RegistrationController | `/management/registrations?page&size&status` | `/management/registrations/search` |
| | `/management/registrations/{id}` | `/management/registrations/detail` |
| RegulationController | `/management/regulations?page&size&keyword&categoryId&status` | `/management/regulations/search` |
| | `/management/regulations/{id}` | `/management/regulations/detail` |
| | `/management/regulations/categories` | `/management/regulations/categories/search` (POST `/categories` là tạo mới) |
| ResidencyRecordController | `/management/residency-records?page&size&studentId&keyword&recordType&schoolYear` | `/management/residency-records/search` |
| RoomCheckoutRequestController | `/management/room-checkout-requests?page&size&keyword&status&building&room&requestType` | `/management/room-checkout-requests/search` |
| | `/{id}`, `/{id}/asset-checklist`, `/{id}/refund-preview` | `/detail`, `/asset-checklist`, `/refund-preview` |
| RoomTransferRequestController | `/management/room-transfer-requests?page&size&keyword&status&currentBuilding&desiredBuilding&fromDate&toDate` | `/management/room-transfer-requests/search` |
| | `/{id}`, `/{id}/price-preview`, `/{id}/asset-checklist` | `/detail`, `/price-preview`, `/asset-checklist` |
| SupportMaintenanceRequestController | `/management/maintenance-requests?page&size&keyword&status&priority&issueType&buildingId` | `/management/maintenance-requests/search` |
| | `/management/maintenance-requests/{id}` | `/management/maintenance-requests/detail` |
| StudentController | `/management/students?…` | Xoá; dùng `POST /management/students/search` đã có |
| | `/management/students/statistics` | `POST /management/students/statistics` |
| | `/management/students/{id}` | `/management/students/detail` |
| IotIncidentManagementController | `/management/iot-incidents?…`, `/management/iot-incidents/{id}` | Xoá; dùng `POST /search` và `POST /details` đã có |
| ChatAiConfigurationController | `/management/chat-ai-configuration` | `POST /management/chat-ai-configuration` (PUT cùng đường dẫn vẫn là lưu) |
| ChatAiController | `/chat-ai/bootstrap` | `POST /chat-ai/bootstrap` |
| CheckInController | `/student/check-in` | `POST /student/check-in` |
| StudentBillController | `/student/bills?page&size&status`, `/student/bills/{id}` | `/student/bills/search`, `/student/bills/detail` |
| StudentMaintenanceRequestController | `/student/maintenance-requests?page&size`, `/{id}` | `/search`, `/detail` (POST gốc là tạo mới) |
| StudentRoomCheckoutRequestController | `/student/room-checkout-requests?page&size`, `/{id}` | `/search`, `/detail` |
| StudentRoomTransferRequestController | `/student/room-transfer-requests?page&size`, `/{id}` | `/search`, `/detail` |
| | `/student/room-transfer-requests/{id}/price-preview` | `/student/room-transfer-requests/request-price-preview` `{ id }` |
| | `/student/room-transfer-requests/price-preview?desiredRoomId=` | `POST /student/room-transfer-requests/price-preview` `{ desiredRoomId }` |
| StudentRequestsController | `/student/requests?page&size&kind&keyword&fromDate&toDate` | `/student/requests/search` |
| StudentRegistrationController | `/student/registrations` (đơn hiện tại) | `/student/registrations/mine` |
| | `/student/registrations/{id}` | `/student/registrations/detail` |
| StudentProfileController | `/student/profile` | Xoá GET; `POST /student/profile` đã có |
| StudentResidencyRecordController | `/student/residency-records` | Xoá GET; `POST /student/residency-records` đã có |

### 15.3 Phía FE

- **Web:** body tạo bằng `filterBody(query)`. Helper này bỏ `undefined`, `null` và chuỗi rỗng, đúng như các câu `if (x) params.set(...)` cũ, và giữ số 0. ID chi tiết gửi `JSON.stringify({ id })`. Không còn lời gọi `httpClient` nào thiếu `method` tới API server; `FilePreview` tải file Cloudinary bằng GET là ngoài server.
- **Mobile:** client mặc định POST và tự `JSON.stringify` body. Đã bỏ 15 chỗ `method: "GET"`, truyền bộ lọc/ID qua `body`.

### 15.4 Kiểm chứng

| Hạng mục | Kết quả |
|---|---|
| Server, H2 | 462 test, 0 lỗi (2 test chỉ dành cho PostgreSQL bị bỏ qua) |
| Server, PostgreSQL (`Test-EntityRelationships.ps1 -Offline -Port 23456`) | **462 test, 0 lỗi, 0 bỏ qua**; thêm test `readEndpointsAcceptPostOnly` (GET → 405) |
| So sánh song song: bản cũ (commit `a4265d8`, gọi GET) và bản mới (gọi POST tương ứng) | **219/219 response khớp** (mã HTTP + JSON; chỉ chuẩn hoá UUID, thời điểm hiện tại, mã ngẫu nhiên và trường `path` của body lỗi). Gồm 90 lời gọi GET → POST: đủ 42 endpoint, các bộ lọc query → body, phân trang, ca 401/403/404/409. Dữ liệu DB sau 18 thao tác ghi khớp: 67 bảng, 164 dòng |
| Web | `tsc -b` sạch, ESLint sạch trên file sửa, 21/21 test |
| Mobile | ESLint sạch trên `src/services`; `tsc --noEmit` còn 4 lỗi **có sẵn từ trước** ở `_layout.tsx`, `LoginScreen.tsx`, `attachments.ts`, `Field.tsx` (trước và sau khi sửa đều 4 lỗi) |

### 15.5 Việc còn lại

- 9 tài liệu đặc tả/tích hợp còn ghi các GET cũ: `BE_ROOM_CHECKOUT_FLOW_SPEC.md`, `FE_ROOM_CHECKOUT_FLOW.md`, `FE_ROOM_TRANSFER_INSPECTION.md`, `FE_STUDENT_INTEGRATION.md`, `quy-trinh-chuyen-phong.md`, `room-transfer-check-in-be-spec.md`, `room-transfer-price-preview-fe-guide.md`, `room-transfer-refund-proof-be-spec.md`, `docs/FE_DORM_SETTLEMENT.md`. Cần cập nhật theo bảng 15.2.
- Bộ Postman `postman/SDMS-Student-Flows.postman_collection.json` đã lỗi thời từ trước đợt này: đường dẫn như `/rooms`, `/registrations/me`, `/check-in/me` không khớp server hiện tại. Nên dựng lại theo route thật thay vì chỉ đổi method.
- Kiểm thử tay trên FE thật (web + mobile) với server mới trước khi deploy, và deploy server cùng FE trong một đợt.


## 16. Mọi bảng có quan hệ được khai báo trong entity

### 16.1 Bảng/nhóm từng đứng riêng

Đối chiếu schema đã commit ở `9f8fcb0` (mốc giai đoạn 1): **67 bảng, 72 FK, 26 thành phần liên thông**. Đây là khóa ngoại vật lý, không chỉ quan hệ dự kiến trong sơ đồ.

**19 bảng không có FK đi hoặc đến:** `attachments`, `campaign_term_reminders`, `iot_devices`, `iot_incidents`, `permission_configurations`, `refund_log`, `role_permissions`, `room_utility_account`, `room_utility_bill`, `room_utility_discipline_proposal`, `room_utility_handover`, `room_utility_notification`, `room_utility_payment_attempt`, `room_utility_report`, `room_utility_schedule`, `room_utility_violation`, `sepay_transactions`, `user_permission_configurations`, `user_permissions`.

Ngoài nhóm nghiệp vụ chính 31 bảng còn 6 nhóm nhỏ chưa nối vào nó:

| Nhóm | Các bảng |
|---|---|
| Người dùng | `users`, `students`, `employees`, `student_emergency_contacts`, `refresh_tokens`, `password_reset_requests` |
| Hóa đơn | `bills`, `bill_payment_attempts` |
| Cấu hình nhắc hạn | `campaign_reminder_configurations`, `campaign_reminder_milestones` |
| Nội quy | `regulation_categories`, `regulation_documents` |
| Bảng giá | `utility_tariff_version`, `utility_tariff_tier` |
| Chat AI | `chat_ai_configurations`, `chat_ai_data_sources`, `chat_ai_quick_questions` |

Bản local bật FK cho 68 quan hệ đã map và bổ sung 8 quan hệ phù hợp nghiệp vụ, đưa **toàn bộ 67 bảng về một mạng 148 FK**. Quan hệ nằm trực tiếp trong các file `models/*.java`; `ForeignKeyGraph.java` chỉ là helper test đọc metadata để phát hiện bảng bị tách, không phải entity và không tạo quan hệ.

### 16.2 Các quan hệ bổ sung

| Entity / thuộc tính JPA | Entity đích | Cột FK |
|---|---|---|
| `RolePermission.grantedBy` | `User` | `granted_by_user_id` mới |
| `RolePermission.configuration` | `PermissionConfiguration` | `configuration_id` mới |
| `RoomUtilityReport.representative` | `Student` | `representative_id` cũ, cho phép null |
| `ChatAiConfiguration.updatedBy` | `User` | `updated_by` mới |
| `CampaignReminderConfiguration.updatedBy` | `User` | `updated_by` mới |
| `RegulationDocument.creator` | `User` | `created_by_user_id` mới |
| `UtilityTariffVersion.creator` | `User` | `created_by_user_id` mới |
| `UtilityTariffVersion.activator` | `User` | `activated_by_user_id` mới |

Phía model gốc có thêm `Building.floors`, `User.permissions`, `Student.emergencyContacts`, `PermissionConfiguration.rolePermissions`, `RegulationCategory.documents`: `@OneToMany(mappedBy = ...)`, LAZY, exclude khỏi Lombok, không cascade/orphanRemoval. `Employee` kế thừa `User`, dùng JOINED với `@PrimaryKeyJoinColumn`, không cần tạo một quan hệ giả trùng với kế thừa.

Không nối tùy tiện mọi bảng trực tiếp với nhau. Mỗi cạnh phải mang ý nghĩa nghiệp vụ; các bảng phụ `@ElementCollection` đã liên kết với bảng chủ. `IotIncident.deviceId` là mã thiết bị nghiệp vụ có thể chưa đăng ký, vẫn giữ scalar; entity sự cố đã có quan hệ thật tới Room/User. MongoDB nằm ngoài phạm vi CSDL quan hệ này.

### 16.3 Bảo toàn dữ liệu và API

- Giữ nguyên cột kiểm toán `role_permissions.granted_by` (kể cả `SYSTEM`), `regulation_documents.created_by`, `utility_tariff_version.created_by/activated_by`. Các cột mới chỉ lưu tham chiếu User khi tìm được tài khoản theo ID hoặc username; người đã mất tài khoản vẫn giữ nguyên nhãn kiểm toán cũ. Response bảng giá tiếp tục trả username gốc từ snapshot, không dereference proxy để đổi lịch sử.
- Báo cáo không có trưởng phòng: migration đổi `representative_id = ''` thành null để FK hợp lệ, accessor response vẫn trả `""` như trước.
- Hai cấu hình mặc định Chat AI/nhắc hạn không có người cập nhật thì FK null; không tạo tài khoản hệ thống giả. Khi admin lưu, service gán `updatedBy` bằng người đang thao tác.
- Set relation bằng reference không tải proxy; các getter ID vẫn không SELECT. Những thông tin kiểm toán dạng snapshot được service gán từ tài khoản đã biết.
- Không thêm cascade xóa lịch sử. Xóa phòng trống dọn tài khoản điện nước hiện tại, tháo FK Room nullable của thiết bị/sự cố IoT và giữ nguyên bản ghi/mã phòng snapshot; toàn bộ trong transaction. Có lịch sử hóa đơn hoặc bàn giao đại diện thì trả conflict để giữ lịch sử, tránh lỗi FK 500. Đây là xử lý bổ sung cần thiết khi bật FK.

### 16.4 Áp dụng trên DB hiện có

1. Sao lưu DB và dừng backend. Thử toàn bộ quy trình trên bản sao trước.
2. Chạy `scripts/migrate-connect-all-tables.sql` vào đúng DB/schema `public`. Script thêm 7 cột tham chiếu nullable, nới nullability của đại diện báo cáo, backfill những liên kết xác định được, tạo snapshot DEFAULT nội bộ cho lịch hóa đơn và kiểm tra đầy đủ 148 cạnh. Có orphan thì nêu bảng/cột và rollback toàn bộ; không tự xóa/sửa các bản ghi đó.
3. Script tự tạo FK còn thiếu trong **cùng transaction**, không dựa vào `ddl-auto=update`. Chạy lặp không tạo trùng constraint hay đổi lại dữ liệu cũ. Chạy SELECT `relationship_orphans_check.sql` sau migration để kiểm kê lại.
4. Khởi động bản build mới với `JPA_DDL_AUTO=validate`, `SQL_INIT_MODE=never`, giữ nguyên DB_URL/volume và các cấu hình tích hợp đang dùng. Không chạy seed hay reset DB.
5. Smoke test đăng nhập, xem/tạo/cập nhật các đối tượng và các luồng FE trên môi trường thử; sau đó mới áp dụng môi trường thật. Việc rollback bản build sau migration cần thử trên bản sao; FK có thể chặn thao tác mà code cũ từng để lọt, nên giữ bản backup phục hồi.

## 17. Gom service và kết quả kiểm chứng

### 17.1 Các service đã gom

| Service được bỏ | Logic chuyển vào |
|---|---|
| `RoomResidentService` | `RoomService`: danh sách sinh viên đang ở phòng |
| `StudentEnrollmentService` | `StudentService`: tạo/nhập sinh viên và kiểm tra trùng |
| `StudentRegistrationCampaignService` | `RegistrationCampaignService`: đợt dành cho sinh viên, điều kiện và chỉ tiêu |
| `RegistrationRepresentativeService` | `RegistrationService`: lọc/tìm đăng ký và đại diện |
| `UtilityPricingService` | `UtilityTariffService`: chọn bảng giá và tính tiền/preview |
| `IotRoomSnapshotService` | `IotDeviceService`: snapshot phòng/thiết bị cho IoT |

Giảm từ **72 xuống 66 class `@Service`**. Controller, AI tool, scheduler/caller liên quan chuyển sang service còn lại, không giữ facade ủy quyền chỉ để duy trì file cũ. Các method chuyển nguyên thuật toán và giữ `@Transactional`; bỏ dependency service tự gọi chính nó sau khi gom. Không gom chuyển phòng/trả phòng/thanh toán hay các đối tượng báo cáo/vi phạm/kỷ luật thành một class lớn: chúng có đối tượng và ranh giới giao dịch riêng.

### 17.2 Kiểm tra hợp đồng và entity

- `ApiContractCompatibilityTests` đối chiếu mốc chụp **trước khi gom**: 267 khai báo endpoint, 2.041 trường DTO, gồm method/path, kiểu tham số/response, annotation quyền và validation. Mốc nằm ở `api-contract-baseline.txt`; không cập nhật theo kết quả sau refactor. Thứ tự thuộc tính annotation được chuẩn hóa vì Java không đảm bảo thứ tự `Annotation.toString()` giữa các JVM.
- `ConsolidatedDomainApiTests`: 8 test HTTP thật qua MockMvc/JWT/JPA cho cư dân phòng, tạo/nhập sinh viên và trùng dữ liệu, đợt đăng ký sinh viên, lọc đại diện, preview bảng giá và snapshot người tạo đã mất tài khoản, token snapshot IoT, xóa phòng trống và giữ lịch sử bàn giao.
- `EntityRelationshipMappingTests`: round-trip 76 quan hệ, FK từ chối ID mồ côi, resolver/ID getter không SELECT, kiểm tra mọi entity có quan hệ thật, đọc 5 collection chiều ngược LAZY, repository/JPQL/Criteria thực thi được.
- Schema PostgreSQL sau migration được `validate` trực tiếp, đếm constraint thật (không nhầm số cặp bảng với số FK). Không tác động DB triển khai trong các lượt test Docker.

### 17.3 Lượt test cuối

Lệnh: `.\scripts\Test-EntityRelationships.ps1 -Offline -Port 15483`. **491 test xanh trong 66 suite, 0 failure/error/skipped** trên PostgreSQL Docker 15.17. Kiểm tra migration giữ 67 bảng/70 dòng dữ liệu mẫu và thêm 1 snapshot DEFAULT kỹ thuật, tạo đủ 148 FK; container/network test đã dọn sau khi chạy. Kết quả chi tiết lấy từ `target/surefire-reports/` và `target/connect-tables-model-final.log`. PostgreSQL dùng container test riêng, không import `.env`, scheduler và các dịch vụ ngoài được cô lập; MongoDB/email/Cloudinary/AI/IoT được giả lập ở ranh giới tích hợp. FE E2E và dịch vụ ngoài thật chưa chạy.


## 18. Supabase đã cập nhật và seed sẵn 21 bảng

### 18.1 Kết quả áp dụng ngày 26/10/2026

- Target là PostgreSQL **17.6** trên Supabase theo `.env`, schema `public`. Người dùng đã yêu cầu cập nhật DB và xác nhận sao lưu toàn bộ 67 bảng, gồm dữ liệu cá nhân/mật khẩu đã băm, vào thư mục `db-backups/` local.
- Backup trước thay đổi: `db-backups/supabase-public-before-relations-20261026-214544.dump`, định dạng custom, **238.757 byte**, đọc lại được đủ 67 mục TABLE DATA. Thư mục backup đã thêm vào `.gitignore`.
- Đã phục hồi backup trên PostgreSQL 17 Docker riêng, chạy migration, đối chiếu schema rồi kiểm tra Hibernate với các model thật trước khi áp dụng Supabase.
- Migration Supabase đã **COMMIT**: 67 bảng, **148 FK validated**, 7 cột tham chiếu mới, 0 orphan; 1 mạng bảng liên thông. Không xóa DB, truncate, reset hoặc chạy lại seed trên DB hiện có.
- Có 12 kết nối JDBC idle trước khi chạy. Không điều khiển tiến trình backend từ xa: transaction khóa ghi 67 bảng (`SHARE ROW EXCLUSIVE`), đặt lock timeout 5 giây và kiểm tra fingerprint/số dòng của mọi bảng trước/sau; nếu thay đổi giá trị cũ ngoài sentinel đại diện đã quy định thì rollback. Kiểm tra này đã qua trước COMMIT.
- Backup có tổng 1.233 dòng; lần thống kê sau có 1.236 dòng vì hệ thống đang chạy ghi thêm 2 sự cố IoT và 1 refresh token. Không bảng nào giảm số dòng. Dữ liệu trong transaction migration được đối chiếu fingerprint và giữ nguyên.
- Hibernate **validate trực tiếp trên Supabase** và đọc đủ 53 entity thành công, không chạy Spring scheduler/initializer/seed và không sửa schema tự động.
- Chưa deploy code backend mới; cần đưa bản code tương ứng lên môi trường chạy để sử dụng đầy đủ các quan hệ/service mới.

### 18.2 Seed khi dựng lại DB

`src/main/resources/database/seed_current.sql` đã xuất lại từ Supabase **sau migration**, có đủ cột tham chiếu mới và đúng phạm vi 21 bảng ở 14.1. Các hướng dẫn cũ nói seed chạy lại sẽ reset giường/sinh viên chỉ áp dụng cho file seed cũ; bản hiện tại đã bỏ toàn bộ UPDATE/reset.

- **21 bảng được chọn, 19 bảng có dữ liệu, tổng 1.197 dòng INSERT**. `user_permissions` và `user_permission_configurations` hiện không có bản ghi; chúng vẫn được Hibernate tạo và có FK đầy đủ, không thêm cấu hình quyền giả.
- Dữ liệu chính: 234 tài khoản, 232 sinh viên, 420 liên hệ khẩn cấp; 4 tòa, 9 tầng, 30 phòng, 118 giường, 16 tài sản; 30 thiết bị, 27 attachment; 9 danh mục/13 văn bản nội quy; cấu hình AI cùng 8 nguồn/5 câu hỏi nhanh; 35 quyền vai trò và 2 cấu hình RBAC; 2 yêu cầu đặt lại mật khẩu theo phạm vi dữ liệu đã chọn.
- File chỉ chứa **INSERT với tên cột rõ ràng và ON CONFLICT DO NOTHING**. Không UPDATE, DELETE, TRUNCATE, đặt lại giường/sinh viên, sửa quyền đang có, `SET search_path`, `set_config` hay chỉ thị `pg_dump` không tương thích Spring.
- Đã tạo DB Docker trống từ entity hiện tại, chạy seed bằng **Spring ScriptUtils** như cơ chế SQL init của ứng dụng: số dòng 21 bảng đúng manifest, 148 FK, 0 orphan, Hibernate đọc đủ entity.
- Đã sửa một giá trị giường trên DB test rồi chạy seed lần hai và so sánh fingerprint mọi bảng: **không giá trị đang có nào bị sửa**, không tăng số dòng do trùng dữ liệu.
- `.env` local và các file mẫu đã ghim `SQL_INIT_DATA_LOCATIONS=classpath:database/seed_current.sql,classpath:database/seed_relationship_defaults.sql`. DB đang dùng vẫn giữ `JPA_DDL_AUTO=validate`, `SQL_INIT_MODE=never`.

**Chỉ khi chủ động dựng một DB trống mới:**

```dotenv
SPRING_PROFILES_ACTIVE=prod
JPA_DDL_AUTO=update
SQL_INIT_MODE=always
SQL_INIT_DATA_LOCATIONS=classpath:database/seed_current.sql,classpath:database/seed_relationship_defaults.sql
```

Hibernate tạo 67 bảng theo entity mới, sau đó seed nạp sẵn dữ liệu 21 bảng. Sau lần khởi động đầu thành công, chuyển về `JPA_DDL_AUTO=validate`, `SQL_INIT_MODE=never` để vận hành. Không cần nạp thêm `seed.sql`/`seed_facilities.sql` khi đã dùng bộ dữ liệu gốc này.

File seed chứa dữ liệu riêng và mật khẩu đã băm, tiếp tục bị `.gitignore`; **máy build image phải có file này trong `src/main/resources/database/`**. Deploy từ Git trên máy khác cần cung cấp file qua cách quản lý dữ liệu riêng, không commit lên repository công khai. Đây là dữ liệu PostgreSQL/metadata file; không sao chép nội dung file Cloudinary hay MongoDB.

### 18.3 Xuất lại seed sau này

Lệnh chỉ đọc DB được cấu hình trong `.env` và cập nhật file seed local:

```powershell
python scripts/Refresh-CurrentSeed.py
```

Script chỉ xuất 21 bảng trong whitelist, dùng `pg_dump --column-inserts --on-conflict-do-nothing`, lọc bỏ các lệnh ngoài INSERT, kiểm tra số dòng trước khi ghi file và không in thông tin đăng nhập hoặc nội dung bản ghi. Cần client PostgreSQL `pg_dump`/`psql` trên PATH hoặc bản PostgreSQL 18 theo đường dẫn Windows chuẩn. Không tự chạy script này mỗi lần khởi động ứng dụng.


### 18.4 Snapshot lịch điện nước DEFAULT khi bật FK

Rà soát cuối phát hiện `BillMilestoneCalculator.apply` lưu `schedule_id = 'DEFAULT'` khi chưa có lịch do BQL tạo. Trước đây cột này không có FK nên ghi được; mô hình mới cần có đích thật để không trả 500 lúc phát hành hóa đơn đầu tiên.

- Thêm `database/seed_relationship_defaults.sql` với đúng **1 dòng** `room_utility_schedule.id = 'DEFAULT'`, chính sách khớp hằng `RoomUtilityPolicy.DEFAULT`, `automatic_issue = false`, không có người tạo giả. `ON CONFLICT DO NOTHING` giữ nguyên cấu hình nếu đã tồn tại.
- Dòng này là snapshot nội bộ trong bảng đã có, **không phải dữ liệu của một bảng mới hay lịch BQL tạo**. `RoomUtilityScheduleService` lọc ID DEFAULT ở truy vấn lịch đang áp dụng, lịch sử và tính kỳ chốt kế tiếp để response/hành vi nghiệp vụ giữ nguyên.
- Migration tự tạo snapshot trước khi kiểm tra/bật FK. Khi dựng DB trống, nạp file này cùng `seed_current.sql`: bộ dữ liệu gốc vẫn đúng phạm vi 21 bảng/1.197 dòng; cộng thêm một dòng kỹ thuật phục vụ FK.
- Đã INSERT duy nhất snapshot này trên Supabase trong transaction, không sửa dữ liệu cũ, không bật tự phát hành hóa đơn; FK vẫn đủ 148.
- Regression mới lưu hóa đơn dùng DEFAULT với FK thật, kiểm tra chính sách, danh sách lịch rỗng như trước và không sinh kỳ chốt tự động. **Toàn bộ 491 test qua**, 0 failure/error/skipped.
- Kiểm tra DB PostgreSQL 17 trống: Hibernate tạo schema → Spring nạp cả hai file seed → đủ 21 bảng dữ liệu gốc và snapshot nội bộ → chạy lại giữ nguyên fingerprint → 148 FK, 0 orphan, đủ 53 entity đọc được. Hibernate validate Supabase sau bổ sung cũng đã qua.

**Trạng thái cuối:** DB Supabase và seed đã cập nhật; không xóa/tạo lại DB thật, không chạy seed reset lên dữ liệu đang vận hành. Code backend mới vẫn cần được deploy từ working tree hiện tại.


## 19. Dọn file tạm và hành vi seed khi deploy

Đã dọn các output sinh tự động trong `target/` (class build, log, script thao tác DB/smoke test dùng một lần, bản chụp và PostgreSQL test cũ), bản seed sao lưu cũ `db-backups/seed_current-before-relations-20261026.sql`, snapshot không được test dùng `src/test/resources/entity-relationships-phase1-schema.txt`, và script reset nghiệp vụ cũ `scripts/reset-business-data.sql` không còn phù hợp mô hình FK hiện tại.

Giữ toàn bộ seed SQL, plan, source/test đang dùng, `scripts/migrate-connect-all-tables.sql` (test upgrade còn dùng), `scripts/Test-EntityRelationships.ps1`, `scripts/Refresh-CurrentSeed.py` và backup DB đầy đủ `db-backups/supabase-public-before-relations-20261026-214544.dump`. Backup và seed chứa dữ liệu riêng vẫn được gitignore. Cấu hình/entity/API không bị xóa.

Kết quả kiểm tra trước khi dọn đã được ghi trong plan: **491 test, 0 lỗi/0 bỏ qua, 66 suite**; smoke test DB trống và Hibernate validate Supabase đều qua. Các log/report cũ trong `target/` đã dọn; chạy script test Docker để tạo lại kết quả khi cần.

- Mặc định của `application.properties`, profile `prod`, `.env` local và các file mẫu đều là **`SQL_INIT_MODE=never`**. Deploy/restart không chạy lại các file seed SQL, dù `SQL_INIT_DATA_LOCATIONS` có liệt kê chúng.
- Khi chủ động dựng DB trống: dùng `JPA_DDL_AUTO=update`, `SQL_INIT_MODE=always`, và hai file `seed_current.sql` + `seed_relationship_defaults.sql` như mục 18. Chuyển về `validate`/`never` sau khi khởi tạo xong.
- Nếu đặt `SQL_INIT_MODE=always` thì SQL seed được gọi **mỗi lần khởi động**, không chỉ lần deploy đầu. `never` không vô hiệu các initializer Java; `PermissionDataInitializer` vẫn kiểm tra cấu hình quyền theo code, tách biệt với nạp file SQL.
