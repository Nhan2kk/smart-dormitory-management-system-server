# Đợt đăng ký theo khóa, chỉ tiêu theo tòa, phân khu tầng nam/nữ

## Khái niệm
- **Khóa** = năm học nhập học `yyyy-yyyy`, lấy từ `Student.enrollmentDate` (năm học bắt đầu từ tháng 8: nhập học
  09/2026 → `2026-2027`), fallback `Student.course`. Năm thứ mấy tính theo năm học hiện tại (`2026-2027` trong năm học
  2026-2027 là năm 1).
- **Phân khu**: `Floor.gender` = `MALE` | `FEMALE` | `null` (không giới hạn). Sinh viên chỉ đặt giường / chuyển phòng tới
  tầng đúng giới tính (`User.gender`, chấp nhận "male"/"Nam"/"female"/"Nữ").
- **Nhiều đợt song song**: được phép; mỗi sinh viên vẫn chỉ có 1 đơn đang hiệu lực.

## Cấu hình đợt (BQL) — `POST /management/registration-campaigns[/{id}/update]`
- `audiences[]`: mỗi phần tử là 1 khóa `audienceCode` ("2026-2027") với khung giờ đăng ký, giờ nhận phòng, `quota`
  riêng; hoặc 1 phần tử duy nhất `"ALL"` (mọi khóa). Khung giờ khóa ⊂ khung giờ đợt, `quota` khóa ≤ `totalQuota`.
- `scopeType = SELECTED_BUILDINGS` → bắt buộc `buildingQuotas: [{ buildingId, quota }]`, mỗi `quota` ≤ số giường trống
  của tòa, tổng ≥ `totalQuota`. `ALL_BUILDINGS` → `totalQuota` ≤ giường trống toàn KTX.
- Response thêm `buildingQuotas: [{ buildingId, buildingName, quota }]`.
- `POST /management/registration-campaigns/{id}/stats` → `{ total, cohorts[], buildings[] }`, mỗi mục có
  `usage: { quota, used, pending, remaining }` (used = chờ thanh toán + đã thanh toán + đã duyệt); tòa kèm `freeBeds` và
  `floors[{ floorName, gender, freeBeds }]`.

## Tầng — `POST /management/floors[/update]`
`gender`: `"male"` | `"female"` | `"none"` (bỏ phân khu) | bỏ trống (giữ nguyên). Không đổi được khi tầng đang có
sinh viên ở/giữ chỗ (409). `FloorResponse.gender`, `RoomResponse.gender`, `BuildingResponse.genderSummary`
(`male`|`female`|`mixed`|null).

## Sinh viên — `POST /student/registration-campaigns/current`
```ts
{ state: 'OPEN'|'NOT_ELIGIBLE'|'UPCOMING'|'NONE', message, campaign /* tương thích cũ */,
  campaigns: [{ campaign, state, eligible, reason, audience, cohortRemaining, totalRemaining,
                buildings: [{ buildingId, buildingName, quota, remaining }] }],
  cohort: '2026-2027', yearOfStudy: 1, gender: 'male' }
```
`NOT_ELIGIBLE` + `message` = "Đợt đăng ký này chỉ dành cho khóa 2026-2027, 2025-2026 (khóa của bạn: 2023-2024)".

## Đặt giường — `POST /student/registrations` (thứ tự kiểm tra)
nợ cũ → đơn đang hiệu lực → đợt mở → khóa thuộc đợt (403 `COHORT_NOT_ELIGIBLE`, 400 `COHORT_MISSING`) → khung giờ khóa →
tòa trong phạm vi → giới tính tầng (400 `GENDER_MISMATCH`/`GENDER_MISSING`) → chỉ tiêu đợt → chỉ tiêu khóa → chỉ tiêu
tòa (409) → giường trống. Đơn lưu snapshot `cohort`. Biên bản nhận phòng hẹn theo `checkInStart` của khóa.

## Migration
`src/main/resources/database/registration_campaign_cohort_schema.sql`.
