# Kế hoạch thanh toán đăng ký KTX bằng QR SePay (BE → FE web → Mobile → Cấu hình)

> Tài liệu này **thay thế mục F** của `KE_HOACH_TRIEN_KHAI_DOT_DANG_KY_KTX_VA_THANH_TOAN_SEPAY.md` và là nguồn chuẩn cho luồng thanh toán đăng ký KTX. Thao tác trên dashboard SePay xem `../sepay-setup-guide.md`.
> Phương án đã chốt: **VietQR + SePay Webhooks** (QR hiển thị ngay trong modal của hệ thống, tiền vào tài khoản ngân hàng KTX, SePay bắn webhook về BE).

---

## 1. Quy tắc nghiệp vụ đã chốt

| # | Quy tắc |
|---|---|
| R1 | Khi sinh viên đặt giường, đơn ở trạng thái `PENDING_PAYMENT`, giường `RESERVED`, **hạn giữ chỗ = thời điểm đặt + 24 giờ** (`registrations.payment_deadline`). Mốc này **không bao giờ bị gia hạn** bởi việc tạo QR. |
| R2 | Bấm **Thanh toán ngay** → BE tạo một mã QR có hiệu lực **15 phút**. 15 phút này **nằm trong** 24 giờ giữ chỗ, không cộng thêm. |
| R3 | Hết 15 phút chưa thanh toán → QR hết hạn trên UI, đơn **tự chuyển sang tình trạng "thanh toán sau"**: vẫn `PENDING_PAYMENT`, vẫn giữ giường, thời gian giữ chỗ tiếp tục đếm từ phút thứ 15 đến đủ 24 giờ. |
| R4 | Trong thời gian giữ chỗ, sinh viên bấm **Tạo mã QR mới** (hoặc mở lại trang) để lấy QR mới 15 phút. Hiệu lực QR = `min(now + 15 phút, payment_deadline)`. Không tạo được QR khi còn dưới 1 phút giữ chỗ. |
| R5 | Bấm **Thanh toán sau** khi đặt giường → không tạo QR; đơn giữ chỗ 24 giờ, sinh viên quay lại bấm **Thanh toán** lúc nào cũng được (áp dụng R2–R4). |
| R6 | Hết 24 giờ (+ khoảng chờ trễ ngân hàng, mặc định 5 phút, mục 3.6) không có tiền → đơn `EXPIRED`, nhả giường, mọi QR của đơn hết hiệu lực, thông báo cho sinh viên. |
| R7 | Sinh viên chuyển khoản xong → SePay bắn webhook → BE xác minh → đơn `APPROVED`, giường `OCCUPIED`, tạo hồ sơ lưu trú + biên bản nhận phòng (luồng `finalizeApproval` hiện có) → **đẩy realtime về UI ngay**, modal chuyển "Thanh toán thành công", trạng thái đơn thành **Đã đăng ký, chờ nhận phòng**. |
| R8 | Tiền chuyển theo **mã QR cũ đã hết hạn** nhưng đơn còn `PENDING_PAYMENT` → vẫn ghi nhận (tiền thật đã vào, có thể sinh viên quét lúc 14:59). Tiền đến khi đơn đã `EXPIRED`/`CANCELLED`, sai số tiền, không có mã → **không tự xác nhận**, đưa vào hàng đối soát cho nhân viên. |
| R9 | Client **không bao giờ** tự đánh dấu đã thanh toán. Bỏ `POST /student/registrations/{id}/payment`. |

Dòng thời gian ví dụ (đặt lúc 08:00 ngày 10/10):

```
08:00  đặt giường + Thanh toán ngay → QR#1 hết hạn 08:15
08:15  QR#1 hết hạn → "Thanh toán sau", vẫn giữ giường đến 08:00 ngày 11/10
14:30  mở lại trang, bấm Tạo mã QR mới → QR#2 hết hạn 14:45
14:38  chuyển khoản → webhook → APPROVED → UI báo thành công ngay
(nếu không trả) 07:50 ngày 11/10 tạo QR#3 → hết hạn 08:00 (bị cắt theo hạn giữ chỗ)
08:00 + 5 phút chờ → EXPIRED, nhả giường
```

---

## 2. Trạng thái

**Đơn đăng ký (`RegistrationStatus`, giữ nguyên enum):** `PENDING_PAYMENT` → `APPROVED` (thành công) | `EXPIRED` (quá 24h) | `CANCELLED` (sinh viên hủy). `PAID` chỉ là trạng thái trung gian trong cùng transaction trước `finalizeApproval`.

**Lần tạo QR (`PaymentAttemptStatus` — enum mới):**

| Trạng thái | Ý nghĩa |
|---|---|
| `PENDING` | QR đang hiệu lực (`qr_expires_at > now`) |
| `EXPIRED` | QR hết 15 phút, hoặc bị thay bởi QR mới, hoặc đơn hết hạn/hủy |
| `PAID` | Tiền đã khớp với mã này |

FE suy ra trạng thái hiển thị:

| Điều kiện | UI |
|---|---|
| đơn `PENDING_PAYMENT` + attempt `PENDING` | QR + đếm ngược 15 phút + "Đang chờ thanh toán…" |
| đơn `PENDING_PAYMENT` + không có attempt còn hiệu lực | "Mã QR đã hết hạn — còn giữ chỗ đến HH:mm dd/MM" + nút **Tạo mã QR mới** |
| đơn `APPROVED` | "Thanh toán thành công — chờ nhận phòng" → nút **Đi tới nhận phòng** |
| đơn `EXPIRED` | "Đã hết thời gian giữ chỗ" + nút **Đăng ký lại** |

---

## 3. Backend (Spring Boot — `smart-dormitory-management-system-server`)

### 3.1. Cấu hình

`application.properties` (thêm):

```properties
app.payment.sepay.enabled=${SEPAY_ENABLED:true}
app.payment.sepay.webhook-secret=${SEPAY_WEBHOOK_SECRET:}
app.payment.sepay.webhook-max-skew-seconds=${SEPAY_WEBHOOK_MAX_SKEW_SECONDS:300}
app.payment.sepay.bank-account-number=${SEPAY_BANK_ACCOUNT_NUMBER:}
app.payment.sepay.bank-code=${SEPAY_BANK_CODE:}
app.payment.sepay.account-holder=${SEPAY_ACCOUNT_HOLDER:}
app.payment.sepay.payment-code-prefix=${SEPAY_PAYMENT_CODE_PREFIX:KTX}
app.payment.sepay.qr-ttl-minutes=${SEPAY_QR_TTL_MINUTES:15}
app.payment.sepay.qr-min-remaining-seconds=60
app.payment.sepay.expiry-grace-minutes=${SEPAY_EXPIRY_GRACE_MINUTES:5}
app.payment.sepay.qr-image-base-url=https://vietqr.app/img
# giữ nguyên: app.registration.payment-deadline-hours=24
```

- Gom vào một class `@ConfigurationProperties(prefix = "app.payment.sepay") SepayProperties` (record/class), có `@Validated` + `@NotBlank` cho secret/tài khoản khi `enabled=true`, để app báo lỗi ngay lúc khởi động nếu thiếu cấu hình.
- `.env.example`: thêm các biến `SEPAY_*` (để trống giá trị).

### 3.2. Entity mới (Hibernate `ddl-auto=update` tự tạo bảng; production `validate` cần migration trước)

**`RegistrationPaymentAttempt`** → bảng `registration_payment_attempts`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | varchar(40) PK | UUID |
| `registration_id` | FK → `registrations` | not null, index |
| `payment_code` | varchar(20) | **unique**, ví dụ `KTX7Q2M9KDA` |
| `amount_vnd` | bigint | snapshot từ `registrations.total_amount` (phải là số nguyên) |
| `status` | varchar(20) | `PaymentAttemptStatus` |
| `qr_expires_at` | timestamptz | `min(created_at + 15', payment_deadline)` |
| `paid_at` | timestamptz | null |
| `sepay_transaction_id` | bigint | null, FK logic → `sepay_transactions.id` |
| `created_at`, `updated_at` | timestamptz | |

**`SepayTransaction`** → bảng `sepay_transactions` (sổ nhận webhook, lưu mọi giao dịch, kể cả không khớp)

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | bigint PK | = `id` của SePay → **chống trùng** |
| `gateway`, `account_number`, `sub_account`, `code`, `content`, `reference_code`, `description` | varchar/text | từ payload |
| `transfer_type` | varchar(5) | `in`/`out` |
| `transfer_amount` | bigint | VND |
| `transaction_date` | timestamptz | parse `yyyy-MM-dd HH:mm:ss` theo `Asia/Ho_Chi_Minh` |
| `raw_payload` | text | body gốc để đối soát |
| `processing_status` | varchar(30) | `SepayTransactionStatus`: `MATCHED`, `IGNORED`, `REVIEW_REQUIRED`, `RESOLVED` |
| `review_reason` | varchar(50) | `AMOUNT_MISMATCH`, `CODE_NOT_FOUND`, `NO_CODE`, `REGISTRATION_NOT_PENDING`, `ALREADY_PAID` |
| `attempt_id`, `registration_id` | varchar(40) | null nếu không khớp |
| `received_at`, `resolved_by`, `resolved_at`, `resolution_note` | | |

Enum mới trong `enums/`: `PaymentAttemptStatus`, `SepayTransactionStatus`, `SepayReviewReason`.

Repository mới:
- `RegistrationPaymentAttemptRepository`: `findByPaymentCode`, `findFirstByRegistrationIdAndStatusOrderByCreatedAtDesc`, `findByRegistrationIdAndStatus`, `existsByPaymentCode`.
- `SepayTransactionRepository`: `existsById`, phân trang theo `processingStatus`.

### 3.3. Class mới (hướng đối tượng, mỗi class một trách nhiệm)

| Class | Package | Trách nhiệm |
|---|---|---|
| `SepayProperties` | `config` | Đọc cấu hình mục 3.1 |
| `PaymentCodeGenerator` | `service.payment` | Sinh `KTX` + 8 ký tự `[A-Z0-9]` (bỏ `0 O 1 I` cho dễ đọc) bằng `SecureRandom`; thử lại nếu trùng |
| `VietQrUrlBuilder` | `service.payment` | Dựng `qrImageUrl` = `{base}?acc=&bank=&amount=&des=&template=compact&showinfo=true&holder=` (URL-encode) |
| `RegistrationPaymentService` | `service.payment` | `initPayment`, `getStatus`, `expireAttemptsOf(registration)` |
| `SepayWebhookVerifier` | `service.payment` | Kiểm `X-SePay-Timestamp` (lệch ≤ 300s) và `X-SePay-Signature = sha256=hex(HMAC_SHA256(secret, ts + "." + rawBody))`, so sánh `MessageDigest.isEqual` |
| `SepayWebhookService` | `service.payment` | Lưu giao dịch (idempotent), khớp mã, gọi xác nhận thanh toán |
| `RegistrationPaymentPublisher` | `service.payment` | Sau commit, `convertAndSendToUser(username, "/queue/registration-payments", event)` |
| `SepayWebhookController` | `controller` | `POST /integrations/sepay/bank-webhook` |
| DTO: `PaymentQrResponse`, `PaymentStatusResponse`, `SepayWebhookPayload`, `RegistrationPaymentEvent` | `dto.payment` | |

### 3.4. API

Tất cả là POST (theo quy ước dự án). Base `/api/sdms/v1`.

**a) `POST /student/registrations/{id}/payment-init`** — tạo hoặc lấy QR đang hiệu lực

Trong một transaction, khóa `findLockedById(id)`:
1. Đơn phải của sinh viên đang đăng nhập (sai → 404).
2. Gọi `expireIfNeeded` hiện có; đơn phải còn `PENDING_PAYMENT` (sai → 409 `REGISTRATION_NOT_PENDING`).
3. `payment_deadline - now < 60s` → 409 `PAYMENT_WINDOW_CLOSED`.
4. Có attempt `PENDING` mà `qr_expires_at - now > 30s` → **trả lại chính attempt đó** (tải lại trang không sinh mã mới, đồng hồ chạy tiếp).
5. Ngược lại: chuyển mọi attempt `PENDING` cũ của đơn sang `EXPIRED`; tạo attempt mới, `qr_expires_at = min(now + 15', payment_deadline)`.

Response `PaymentQrResponse`:

```json
{
  "registrationId": "…",
  "attemptId": "…",
  "paymentCode": "KTX7Q2M9KDA",
  "amount": 4800000,
  "bankCode": "MBBank",
  "accountNumber": "0123456789",
  "accountHolder": "KY TUC XA ...",
  "transferContent": "KTX7Q2M9KDA",
  "qrImageUrl": "https://vietqr.app/img?acc=…&bank=MBBank&amount=4800000&des=KTX7Q2M9KDA&template=compact&showinfo=true&holder=…",
  "qrExpiresAt": "2026-10-10T01:15:00Z",
  "paymentDeadline": "2026-10-11T01:00:00Z",
  "serverTime": "2026-10-10T01:00:02Z",
  "attemptStatus": "PENDING",
  "registrationStatus": "PENDING_PAYMENT"
}
```

`serverTime` để FE bù lệch đồng hồ máy khách khi đếm ngược.

**b) `POST /student/registrations/{id}/payment-status`** — đọc trạng thái từ DB (không gọi SePay)

```json
{
  "registrationId": "…",
  "registrationStatus": "PENDING_PAYMENT | APPROVED | EXPIRED | CANCELLED",
  "attemptId": "…", "paymentCode": "KTX…", "attemptStatus": "PENDING | EXPIRED | PAID | null",
  "qrExpiresAt": "…", "paymentDeadline": "…", "paidAt": null, "serverTime": "…"
}
```

**c) `POST /integrations/sepay/bank-webhook`** — public, chỉ SePay gọi (mục 3.5).

**d) Bỏ** `POST /student/registrations/{id}/payment` (xóa `pay()` trong controller/service). Nếu cần demo không có SePay, dùng Test mode của SePay chứ không giữ endpoint tự xác nhận.

**e) Màn đối soát cho nhân viên (giai đoạn 2):**
- `POST /management/payments/sepay-transactions/search` — lọc `processingStatus`, phân trang.
- `POST /management/payments/sepay-transactions/{id}/resolution` — ghi `RESOLVED` + ghi chú (hoàn tiền thủ công / đã xử lý), có audit log.

`RegistrationResponse` hiện có giữ `paymentDeadline`; thêm `paidAt` (từ attempt `PAID`) để màn lịch sử hiển thị.

### 3.5. Xử lý webhook (`SepayWebhookController` + `SepayWebhookService`)

```java
@PostMapping(value = "/integrations/sepay/bank-webhook", consumes = MediaType.APPLICATION_JSON_VALUE)
public ResponseEntity<Map<String, Boolean>> receive(
        @RequestHeader("X-SePay-Timestamp") String timestamp,
        @RequestHeader("X-SePay-Signature") String signature,
        @RequestBody String rawBody) {           // raw body: bắt buộc để kiểm chữ ký
    verifier.verify(timestamp, signature, rawBody);   // sai → ApiException 401
    webhookService.handle(rawBody);
    return ResponseEntity.ok(Map.of("success", true));
}
```

`SepayWebhookService.handle(rawBody)` — `@Transactional`:

1. Parse JSON → `SepayWebhookPayload`. Nếu `sepay_transactions` đã có `id` → **return** (trùng, vẫn trả success).
2. Lưu `SepayTransaction` (insert; bắt `DataIntegrityViolationException` khi hai request trùng chạy song song → coi như trùng).
3. `transferType != "in"` hoặc `accountNumber` khác tài khoản cấu hình → `IGNORED`.
4. Lấy mã: `code` của payload; nếu `null` thì tìm regex `KTX[A-Z0-9]{8}` trong `content` (không phân biệt hoa thường). Không có → `REVIEW_REQUIRED/NO_CODE`.
5. `findByPaymentCode` không thấy → `REVIEW_REQUIRED/CODE_NOT_FOUND`.
6. Khóa đơn `registrationRepository.findLockedById(attempt.registrationId)` (cùng khóa với scheduler hết hạn → không tranh chấp).
7. Đơn không còn `PENDING_PAYMENT` → `REVIEW_REQUIRED/REGISTRATION_NOT_PENDING` (hoặc `ALREADY_PAID` nếu đơn đã `APPROVED` — chuyển hai lần).
8. `transferAmount != attempt.amountVnd` → `REVIEW_REQUIRED/AMOUNT_MISMATCH` (giai đoạn đầu không tự xác nhận thiếu/thừa).
9. Hợp lệ (kể cả attempt đã `EXPIRED` do quá 15 phút — R8):
   - attempt → `PAID`, `paid_at`, `sepay_transaction_id`; các attempt `PENDING` khác của đơn → `EXPIRED`.
   - `registrationService.confirmPaidBySepay(registration, attempt)` → set `PAID` → `finalizeApproval(registration, "SePay " + paymentCode, "sepay")` (hàm hiện có: giường `OCCUPIED`, hồ sơ lưu trú, `APPROVED`, thông báo, biên bản nhận phòng) + audit `THANH_TOAN_DANG_KY_KTX` kèm `sepayTransactionId`.
   - Transaction → `MATCHED`.
   - `RegistrationPaymentPublisher.publishAfterCommit(...)` với `status=PAID`.
10. Có `REVIEW_REQUIRED` → `notifier.staff(...)` "Có giao dịch SePay cần đối soát".

Mọi nhánh đều trả `{"success": true}` (đã lưu bền vững). Chỉ trả lỗi khi sai chữ ký (401) hoặc lỗi DB (500 → SePay gửi lại, nhờ bước 1 nên an toàn).

### 3.6. Hết hạn giữ chỗ (sửa `RegistrationService`)

- `expireDueRegistrations()` (đã có, chạy mỗi 60s) và `expireIfNeeded()`: điều kiện hết hạn đổi thành `payment_deadline + expiry-grace-minutes < now`. Khoảng chờ 5 phút chỉ để hứng webhook ngân hàng gửi trễ; UI vẫn hiển thị hạn là `payment_deadline` và không cho tạo QR sau mốc đó (R4).
- Khi chuyển `EXPIRED` hoặc `cancel()`: gọi `registrationPaymentService.expireAttemptsOf(registration)` và publish sự kiện `status=EXPIRED` / `CANCELLED`.
- `expireDueRegistrations` hiện chưa ghi audit như `expireIfNeeded` → gom chung một hàm `expire(registration, actor)` để hai chỗ giống nhau (actor hệ thống cho scheduler).
- Không cần job riêng cho QR 15 phút: QR hết hạn được suy ra từ `qr_expires_at` lúc đọc; `payment-init` dọn attempt cũ khi tạo mới.

### 3.7. Realtime

- `WebSocketConfig.authorizeSubscription`: thêm `"/user/queue/registration-payments"` vào nhóm kênh riêng từng người.
- `RegistrationPaymentPublisher` dùng `TransactionSynchronizationManager.registerSynchronization(afterCommit)` giống `BusinessNotifier`, gửi tới username của sinh viên (tra `UserRepository` theo `studentId`).
- Payload `RegistrationPaymentEvent`:

```json
{ "registrationId": "…", "attemptId": "…", "status": "PAID | EXPIRED | CANCELLED",
  "registrationStatus": "APPROVED", "paidAt": "…", "amount": 4800000 }
```

- Thông báo thường (`/user/queue/notifies`) vẫn phát như hiện tại ("Đăng ký KTX đã được duyệt") — kênh payment chỉ để đóng modal tức thì.

### 3.8. Bảo mật

- `SecurityConfig`: thêm `"/integrations/sepay/bank-webhook"` vào khối `requestMatchers(HttpMethod.POST, ...).permitAll()` — **chỉ path này**.
- Giới hạn body webhook (ví dụ 64KB) bằng kiểm tra độ dài `rawBody`.
- Không log secret, chữ ký; log `id`, `code`, `transferAmount`.
- Endpoint `payment-init`/`payment-status` nằm dưới `/student/**` (đã yêu cầu đăng nhập) + kiểm tra chủ đơn.

### 3.9. Kiểm thử BE (JUnit + MockMvc)

- `SepayWebhookVerifierTest`: đúng chữ ký; sai chữ ký; timestamp lệch > 300s; body bị sửa 1 ký tự.
- `RegistrationPaymentServiceTest`: tạo QR lần đầu; gọi lại khi QR còn hạn → cùng mã; QR hết hạn → mã mới, mã cũ `EXPIRED`; QR bị cắt theo `payment_deadline`; còn < 60s → 409; đơn không phải của mình → 404.
- `SepayWebhookServiceTest`: đúng tiền → `APPROVED` + biên bản nhận phòng; gửi trùng `id` → không tạo thêm hồ sơ; mã QR cũ đã hết 15' nhưng đơn còn chờ → `APPROVED`; sai tiền / không mã / mã lạ / đơn `EXPIRED` → `REVIEW_REQUIRED`; `transferType=out` → `IGNORED`.
- Đồng thời: webhook và scheduler hết hạn chạy cùng lúc trên một đơn → chỉ một kết quả.
- Chạy `./mvnw.cmd test`.

---

## 4. Frontend web (`smart-dormitory-management-system`)

### 4.1. Types & API

- `src/common/types/registration-payment.type.ts` (mới): `PaymentQr`, `PaymentStatus`, `RegistrationPaymentEvent`, `PaymentAttemptStatus = 'PENDING' | 'EXPIRED' | 'PAID'`.
- `features/dormitory-registration/api/registration.api.ts`:
  - thêm `initPayment(id)` → `POST /student/registrations/{id}/payment-init`
  - thêm `getPaymentStatus(id)` → `POST /student/registrations/{id}/payment-status`
  - **xóa** `pay(id)`.
- `features/dormitory-registration/api/registration-payment.socket.ts` (mới): dùng lại `stomp-connection.ts` hiện có, subscribe `/user/queue/registration-payments`.

### 4.2. Hook `useRegistrationPayment(registrationId)`

Một hook duy nhất quản lý vòng đời thanh toán:

- `open()` → gọi `initPayment`, lưu `qr`, tính `clockOffset = serverTime - Date.now()`.
- Đồng hồ 1s: `qrRemaining = qrExpiresAt - (Date.now() + clockOffset)`, `holdRemaining = paymentDeadline - …`.
- `qrRemaining <= 0` → `phase = 'qr_expired'` (không gọi API).
- `regenerate()` → gọi lại `initPayment`.
- Nhận event socket `PAID` cho đúng `registrationId` → `phase = 'paid'`.
- Fallback khi socket mất kết nối hoặc tab quay lại foreground (`visibilitychange`): gọi `getPaymentStatus` (chỉ DB của mình; poll 5s **chỉ khi socket đang ngắt** và modal đang mở).
- Lỗi API → `notify(getErrorMessage(e), 'error')` (toast, không hiện lỗi inline).

### 4.3. Component `RegistrationPaymentModal` (mới, trong `features/dormitory-registration/components/`)

Thay `PaymentModal` (QR vẽ giả + nút "Tôi đã chuyển khoản") cho luồng đăng ký:

| phase | Nội dung |
|---|---|
| `loading` | skeleton QR |
| `waiting` | `<img src={qr.qrImageUrl}>`, ngân hàng, số TK (nút copy), chủ TK, **số tiền** (copy), **nội dung chuyển khoản** `KTX…` (copy), đồng hồ "QR hết hạn sau 14:52", dòng phụ "Giữ chỗ đến 08:00 11/10/2026", chỉ báo "Đang chờ thanh toán…" |
| `qr_expired` | QR mờ + "Mã QR đã hết hạn. Bạn vẫn được giữ chỗ đến …" + nút **Tạo mã QR mới** + nút **Để sau** (đóng modal) |
| `paid` | icon thành công, "Thanh toán thành công! Bạn đã đăng ký phòng {room} – giường {bed}. Vui lòng chờ nhận phòng." + nút **Đi tới nhận phòng** (`ROUTE_PATHS.studentCheckIn`) |
| `hold_expired` | "Đã hết thời gian giữ chỗ" + nút **Đăng ký lại** |

Không còn nút tự xác nhận. Giờ hiển thị theo `Asia/Ho_Chi_Minh`. Thêm khóa i18n vào `vi.ts`/`en.ts` (`dormRegistration.payment.*`).

### 4.4. Sửa `DormRegistrationPage.tsx`

- `handleSubmit` (Thanh toán ngay): sau `createRegistration()` mở `RegistrationPaymentModal` (modal tự gọi `initPayment`). Bỏ `pendingPayment.amount/description`, bỏ `MOCK_STUDENT_PAYMENT_ACCOUNT`.
- `handlePayLater`: giữ nguyên (chỉ tạo đơn).
- `handlePayExisting` (đơn đang chờ): mở modal → BE trả QR cũ nếu còn hạn, hoặc tạo QR mới.
- Xóa `handlePaymentConfirm`.
- Khi modal báo `paid`: `setExistingRegistration` bằng đơn mới (gọi `getMine`) → thẻ trạng thái hiện **"Đã đăng ký – chờ nhận phòng"**.
- Đồng hồ giữ chỗ hiện có (`paymentDeadlineMs`) giữ nguyên, hiển thị trên thẻ đơn đang chờ: "Còn giữ chỗ 23:41:10 — Thanh toán".
- Khi đồng hồ giữ chỗ về 0 → gọi `getMine()` để BE chuyển `EXPIRED`.
- `utils/registrationStatus.ts`: nhãn `approved` = "Đã thanh toán – chờ nhận phòng".

`PaymentModal` cũ vẫn dùng cho hóa đơn (`StudentBillsPage`) và yêu cầu (`StudentRequestsPage`) — ngoài phạm vi, ghi chú để làm sau theo cùng cơ chế.

---

## 5. Mobile (`smart-dormitory-management-system-mobile`, Expo)

Theo quy ước: interface ở `src/models`, gọi API ở `src/services`, enum ở `src/enums`.

- `src/enums/payment.enum.ts`: `PaymentAttemptStatus`, `RegistrationPaymentEventStatus`.
- `src/models/registration-payment.model.ts`: `PaymentQr`, `PaymentStatus`, `RegistrationPaymentEvent`.
- `src/services/registration.service.ts`: thêm `initPayment(id)`, `paymentStatus(id)`; **xóa** `pay(id)`.
- `features/realtime/RealtimeProvider.tsx`: thêm subscription `/user/queue/registration-payments`, expose `lastRegistrationPayment`.
- `features/debts/PaymentScreen.tsx` (nhánh `registrationId`):
  - Bỏ `QR_LIFETIME` cố định, `QrCode seed` giả và nút xác nhận; hiển thị `<Image source={{ uri: qr.qrImageUrl }}>`.
  - Đồng hồ theo `qrExpiresAt` + `serverTime`; hết hạn → overlay "Mã QR đã hết hạn" + nút **Tạo mã QR mới** (gọi `initPayment`), dòng "Giữ chỗ đến …".
  - Nghe `lastRegistrationPayment` (PAID) → màn "Thanh toán thành công – chờ nhận phòng" → nút sang `/check-in`.
  - Khi app trở lại foreground (`AppState`) → gọi `paymentStatus`.
  - Nút "Mở app ngân hàng" (tùy chọn): giữ ảnh QR, cho phép lưu ảnh để quét từ app ngân hàng.
- `RegisterDormScreen.tsx`: luồng `payNow` / `payLater` giữ nguyên; `payLaterBody` sửa nội dung "Giữ chỗ 24 giờ, thanh toán bằng QR bất kỳ lúc nào trong thời gian này".
- Nhánh `billId` của `PaymentScreen` giữ nguyên (ngoài phạm vi).

---

## 6. Cấu hình & triển khai

1. **SePay dashboard** (chi tiết: `../sepay-setup-guide.md`):
   - Bật Test mode, thêm tài khoản ngân hàng test.
   - Cấu trúc mã thanh toán: tiền tố `KTX`, hậu tố 8–8, **Số và chữ**.
   - Webhook: **Có tiền vào**, URL `https://<host>/api/sdms/v1/integrations/sepay/bank-webhook`, bảo mật **HMAC-SHA256**, lọc theo mã thanh toán, bật retry.
2. **`.env` server**: `SEPAY_WEBHOOK_SECRET`, `SEPAY_BANK_ACCOUNT_NUMBER`, `SEPAY_BANK_CODE`, `SEPAY_ACCOUNT_HOLDER` (+ các giá trị mặc định mục 3.1).
3. **URL webhook**: dùng server đã deploy `https://sdms-server.duckdns.org/api/sdms/v1/integrations/sepay/bank-webhook` (web và mobile cùng trỏ vào đây, không cần ngrok). Chỉ khi debug BE trên máy local mới chạy `ngrok http 8080` và đổi URL webhook Test mode sang URL ngrok.
4. **Production**: domain HTTPS qua nginx (`deploy/`), lặp lại cấu hình SePay trên Live, cập nhật `.env` production; nếu `JPA_DDL_AUTO=validate` phải tạo 2 bảng mới bằng migration trước khi deploy.
5. **FE web / mobile**: không thêm biến môi trường (dùng API + WebSocket sẵn có). Ảnh QR tải từ `vietqr.app` — nếu FE có CSP `img-src`, thêm domain này.

---

## 7. Thứ tự thực hiện

| Bước | Việc | Hoàn thành khi |
|---|---|---|
| 1 | BE: `SepayProperties`, enum, 2 entity, repository | App khởi động, Hibernate tạo bảng |
| 2 | BE: `PaymentCodeGenerator`, `VietQrUrlBuilder`, `RegistrationPaymentService`, API `payment-init`/`payment-status` | Gọi bằng Postman ra QR quét được |
| 3 | BE: `SepayWebhookVerifier`, `SepayWebhookService`, controller, `SecurityConfig` | Mô phỏng giao dịch Test mode → đơn `APPROVED` |
| 4 | BE: sửa hết hạn (grace, expire attempts, audit), publisher + `WebSocketConfig`, bỏ `pay()` | Test JUnit mục 3.9 xanh |
| 5 | FE web: types, API, socket, hook, `RegistrationPaymentModal`, sửa trang đăng ký | Đặt giường → QR → mô phỏng → modal báo thành công không cần F5 |
| 6 | Mobile: enum/model/service, `PaymentScreen`, realtime | Như bước 5 trên app |
| 7 | BE+FE: màn đối soát giao dịch `REVIEW_REQUIRED` (giai đoạn 2) | Nhân viên xem & đánh dấu đã xử lý |
| 8 | Live: chuyển khoản thật 2.000đ (đơn test giá nhỏ) | Toàn luồng chạy với tiền thật |

## 8. Kịch bản kiểm thử end-to-end

1. Thanh toán ngay → quét → trả đúng tiền trong 15' → UI báo thành công tức thì, đơn "chờ nhận phòng", có biên bản nhận phòng.
2. Thanh toán ngay → để QR hết 15' → modal hiện "hết hạn, giữ chỗ đến …" → Tạo mã QR mới → trả → thành công.
3. Thanh toán sau → 3 giờ sau mở lại → Thanh toán → QR → trả → thành công.
4. Không trả trong 24h → sau hạn + 5' đơn `EXPIRED`, giường trống, sinh viên nhận thông báo.
5. Trả bằng mã QR cũ đã hết 15' (đơn còn hạn) → vẫn thành công.
6. Trả sau khi đơn `EXPIRED` → không tự duyệt, giao dịch `REVIEW_REQUIRED`, nhân viên nhận thông báo.
7. Sai số tiền / nội dung không có mã → `REVIEW_REQUIRED`.
8. SePay gửi lại cùng webhook (bấm gửi lại trong Lịch sử) → không tạo hồ sơ lần 2.
9. Sai Secret Key → 401, đơn không đổi.
10. Tắt mạng FE trong lúc chờ → bật lại → hook gọi `payment-status` → hiện đúng trạng thái.
11. Mở trang trên 2 tab → cả hai nhận thành công cùng lúc.
