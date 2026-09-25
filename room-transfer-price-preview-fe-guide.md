# HƯỚNG DẪN FE: HIỂN THỊ CHÊNH LỆCH GIÁ PHÒNG TRONG MODAL CHUYỂN PHÒNG

> **Đối tượng đọc:** dev frontend (`smart-dormitory-management-system`).
> **Trạng thái BE:** đã hiện thực xong — chỉ cần FE dùng field mới.
> **Không breaking:** chỉ **thêm field** vào response cũ, FE hiện tại vẫn chạy bình thường.

## 1. Mục tiêu

Khi sinh viên chọn phòng muốn chuyển đến trong modal chuyển phòng, hiển thị ngay:

1. Số tiền phải nộp thêm / được hoàn trả (đã có sẵn từ trước).
2. **Mới:** dòng giải thích cách tính, ví dụ:
   > Phòng hiện tại 1.500.000đ/tháng → phòng mới 1.700.000đ/tháng: chênh **200.000đ/tháng** × **6 tháng còn lại** = **1.200.000đ**

Lý do cần giải thích: số tiền là chênh lệch **cả phần kỳ còn lại**, không phải 1 tháng. Nếu chỉ hiện "1.200.000đ" thì sinh viên tưởng hệ thống tính sai vì 2 phòng chỉ chênh 200.000đ/tháng.

## 2. API

Không có endpoint mới. Modal đã gọi sẵn (trong `RoomTransferFields.tsx` qua `roomTransferRequestApi.previewPriceForRoom`):

```http
GET /student/room-transfer-requests/price-preview?desiredRoomId={roomId}
```

BE tự lấy phòng hiện tại từ hồ sơ lưu trú của sinh viên đăng nhập, FE chỉ truyền phòng đích.

Hai endpoint xem trước còn lại cũng trả **cùng cấu trúc** (dùng khi yêu cầu đã tạo và còn `pending`):

| Endpoint | Ai dùng |
|---|---|
| `GET /student/room-transfer-requests/{id}/price-preview` | Sinh viên |
| `GET /management/room-transfer-requests/{id}/price-preview` | BQL |

### Response

```json
{
  "priceDifferenceAmount": 1200000,
  "refundAmount": null,
  "currentRoomPrice": 1500000,
  "desiredRoomPrice": 1700000,
  "monthlyDifference": 200000,
  "remainingMonths": 6,
  "totalMonths": 6
}
```

| Field | Kiểu | Trạng thái | Ý nghĩa |
|---|---|---|---|
| `priceDifferenceAmount` | `number \| null` | cũ | Sinh viên phải **nộp thêm**. `null` nếu phòng mới không đắt hơn |
| `refundAmount` | `number \| null` | cũ | KTX phải **hoàn trả**. `null` nếu phòng mới không rẻ hơn |
| `currentRoomPrice` | `number \| null` | **mới** | Giá thuê **1 tháng** của phòng hiện tại |
| `desiredRoomPrice` | `number \| null` | **mới** | Giá thuê **1 tháng** của phòng muốn chuyển đến |
| `monthlyDifference` | `number \| null` | **mới** | `desiredRoomPrice − currentRoomPrice`, **có dấu** (dương = phòng mới đắt hơn, âm = rẻ hơn) |
| `remainingMonths` | `number \| null` | **mới** | Số tháng còn lại của kỳ đăng ký (hệ số nhân với `monthlyDifference`). **Có thể lẻ nửa tháng** (vd `5.5`) — xem mục 4 |
| `totalMonths` | `number \| null` | **mới** | Tổng số tháng của kỳ đăng ký (6 hoặc 12) |

Quan hệ: `|priceDifferenceAmount hoặc refundAmount| = |monthlyDifference| × remainingMonths` (đã làm tròn về đồng).

### Các trường hợp `null` / `0` cần xử lý

| Tình huống | Response | FE hiển thị |
|---|---|---|
| Phòng mới đắt hơn | `priceDifferenceAmount > 0`, `refundAmount = null`, `monthlyDifference > 0` | "Bạn có thể phải nộp thêm khoảng …" + dòng giải thích |
| Phòng mới rẻ hơn | `refundAmount > 0`, `priceDifferenceAmount = null`, `monthlyDifference < 0` | "KTX có thể hoàn trả cho bạn khoảng …" + dòng giải thích |
| Hai phòng cùng giá | cả hai `null`, `monthlyDifference = 0` | "Không phát sinh chênh lệch giá phòng." (không cần dòng giải thích) |
| Đã hết kỳ (`remainingMonths = 0`) | cả hai `null`, `monthlyDifference ≠ 0` | "Không phát sinh chênh lệch…" + ghi chú "kỳ ở đã kết thúc, không tính chênh lệch" |
| Không có dữ liệu để tính (`remainingMonths = null`, `totalMonths = null`) | cả hai `null` | Chỉ hiện "Không phát sinh chênh lệch…", **không** hiện dòng giải thích |
| Gọi API lỗi | HTTP lỗi | Giữ nguyên hành vi hiện tại: ẩn khối chênh lệch (`setPricePreview(null)`) |

> Chỉ hiện dòng giải thích khi `remainingMonths !== null && monthlyDifference !== null && monthlyDifference !== 0`.

## 3. Việc cần làm ở FE

### 3.1 Type — `src/features/room-transfer-requests/api/room-transfer-request.api.ts`

Mở rộng `RoomTransferPricePreview` (đang ở ~dòng 105):

```ts
export interface RoomTransferPricePreview {
  priceDifferenceAmount: number | null
  refundAmount: number | null
  // Mới — dùng để giải thích cách tính
  currentRoomPrice: number | null
  desiredRoomPrice: number | null
  monthlyDifference: number | null
  remainingMonths: number | null
  totalMonths: number | null
}
```

Không cần sửa hàm `previewPriceForRoom` / `previewPrice` / `previewPriceAdmin` (chúng chỉ trả nguyên response).

### 3.2 i18n — `src/app/i18n/locales/vi.ts` và `en.ts`

Thêm vào `studentRequests.form.priceEstimate` (cạnh `title`, `extraToPay`, `refundToStudent`, `noDifference`):

```ts
// vi.ts
breakdown: {
  rooms: 'Phòng hiện tại {{current}}/tháng → phòng mới {{desired}}/tháng',
  monthlyExtra: 'Phòng mới đắt hơn {{amount}}/tháng',
  monthlyRefund: 'Phòng mới rẻ hơn {{amount}}/tháng',
  formula: '{{monthly}}/tháng × {{months}} tháng còn lại = {{total}}',
  periodEnded: 'Kỳ ở hiện tại đã kết thúc nên không tính chênh lệch.',
},

// en.ts
breakdown: {
  rooms: 'Current room {{current}}/month → new room {{desired}}/month',
  monthlyExtra: 'New room costs {{amount}}/month more',
  monthlyRefund: 'New room costs {{amount}}/month less',
  formula: '{{monthly}}/month × {{months}} remaining months = {{total}}',
  periodEnded: 'Your current stay period has ended, so no price difference is charged.',
},
```

> `vi.ts` / `en.ts` đang có thay đổi chưa commit — chỉ thêm khối `breakdown`, đừng ghi đè các key khác.

### 3.3 Giao diện — `src/common/components/RoomTransferRequest/RoomTransferFields.tsx`

Sửa component `PriceDifferencePreview` (cuối file): giữ nguyên dòng tiêu đề hiện có, **thêm phần giải thích bên dưới**. Gợi ý:

```tsx
function PriceDifferencePreview({ preview, money }: {
  preview: RoomTransferPricePreview
  money: (value: number) => string
}) {
  const { t } = useTranslation()
  const hasExtra = preview.priceDifferenceAmount !== null && preview.priceDifferenceAmount > 0
  const hasRefund = preview.refundAmount !== null && preview.refundAmount > 0
  const tone = hasExtra ? 'soft-warning' : hasRefund ? 'soft-accent' : 'bg-surface-muted text-app-muted'
  const Icon = hasExtra ? ArrowUpCircle : hasRefund ? ArrowDownCircle : MinusCircle

  const total = hasExtra ? preview.priceDifferenceAmount : hasRefund ? preview.refundAmount : null
  const showBreakdown =
    preview.monthlyDifference !== null &&
    preview.monthlyDifference !== 0 &&
    preview.remainingMonths !== null
  const periodEnded = showBreakdown && preview.remainingMonths === 0

  return (
    <div className={`${tone} rounded-lg p-3`}>
      <div className="flex items-start gap-2.5">
        <Icon size={18} className="mt-0.5 shrink-0" />
        <div className="space-y-1">
          <p className="font-semibold">{/* dòng kết quả giữ nguyên như hiện tại */}</p>

          {showBreakdown && preview.currentRoomPrice !== null && preview.desiredRoomPrice !== null && (
            <p>
              {t('studentRequests.form.priceEstimate.breakdown.rooms', {
                current: money(preview.currentRoomPrice),
                desired: money(preview.desiredRoomPrice),
              })}
            </p>
          )}
          {showBreakdown && !periodEnded && total !== null && (
            <p>
              {t('studentRequests.form.priceEstimate.breakdown.formula', {
                monthly: money(Math.abs(preview.monthlyDifference!)),
                months: preview.remainingMonths,
                total: money(total),
              })}
            </p>
          )}
          {periodEnded && (
            <p>{t('studentRequests.form.priceEstimate.breakdown.periodEnded')}</p>
          )}
        </div>
      </div>
    </div>
  )
}
```

Lưu ý:
- `money` là hàm format tiền sẵn có trong `RoomTransferFields` (`Intl.NumberFormat` + " đ"). Dùng lại, không tạo hàm mới.
- Tuân thủ `PROJECT_RULES.md`: dùng class màu semantic (`soft-warning`, `soft-accent`, `text-app-muted`…), không viết mã màu trực tiếp, không hard-code chuỗi (mọi chữ qua i18n).
- Khối chỉ hiển thị khi đã chọn phòng (`selectedRoom` — logic hiện có, không đổi).

### 3.4 (Tuỳ chọn) Các màn khác dùng preview

Nếu trang chi tiết yêu cầu của BQL/sinh viên đang hiển thị kết quả `previewPrice` / `previewPriceAdmin` (yêu cầu còn `pending`), có thể tái sử dụng `PriceDifferencePreview` ở trên vì response cùng cấu trúc. Nên tách `PriceDifferencePreview` ra `src/common/components` nếu dùng ở nhiều nơi (theo `PROJECT_RULES.md` mục 1).

## 4. Cách tính (để FE hiểu số liệu, không cần tự tính lại)

```
monthlyDifference = giá phòng mới/tháng − giá phòng cũ/tháng
số tiền           = monthlyDifference × remainingMonths      (làm tròn về đồng)
remainingMonths   = totalMonths − usedMonths                  (có thể lẻ 0.5)
usedMonths        = số tháng nguyên đã ở + phần lẻ
                    phần lẻ = 0 ngày       → +0
                    phần lẻ 1–15 ngày      → +0.5 tháng
                    phần lẻ trên 15 ngày   → +1 tháng
```

- `totalMonths`: kỳ đăng ký của sinh viên (6 hoặc 12 tháng).
- Số tháng đã ở tính từ ngày bắt đầu ở (`stayStartDate` của biên bản nhận phòng đăng ký) đến hôm nay theo quy tắc trên: ở **15 ngày lẻ trở xuống tính nửa tháng, trên 15 ngày tính trọn 1 tháng**. Ví dụ bắt đầu ở 25/09, chuyển ngày 05/10 (10 ngày) → đã ở 0.5 tháng, còn 5.5 tháng.
- FE hiển thị `remainingMonths` đúng như BE trả (`5.5` → "5,5 tháng"); không làm tròn.
- Sinh viên chuyển phòng nhiều lần vẫn tính theo mốc bắt đầu kỳ **đăng ký gốc**, không reset theo lần chuyển.
- **FE không tự tính** số tiền. Luôn lấy `priceDifferenceAmount` / `refundAmount` từ BE; các field mới chỉ để trình bày.

Ví dụ:

| Phòng cũ | Phòng mới | Còn lại | Kết quả |
|---|---|---|---|
| 1.500.000đ | 1.700.000đ | 6 tháng | nộp thêm 1.200.000đ (`monthlyDifference = 200000`) |
| 1.600.000đ | 1.500.000đ | 6 tháng | hoàn 600.000đ (`monthlyDifference = -100000`) |
| 1.500.000đ | 1.700.000đ | 3 tháng | nộp thêm 600.000đ |
| 1.500.000đ | 1.700.000đ | 5.5 tháng (ở 10 ngày) | nộp thêm 1.100.000đ (`200000 × 5.5`) |
| 1.500.000đ | 1.700.000đ | 5 tháng (ở 16 ngày) | nộp thêm 1.000.000đ |
| 1.500.000đ | 1.500.000đ | — | không chênh lệch (`monthlyDifference = 0`) |

## 5. Checklist test

- [ ] Chọn phòng đắt hơn → hiện "phải nộp thêm" + dòng phòng cũ/mới + dòng `200.000 đ/tháng × 6 tháng còn lại = 1.200.000 đ`.
- [ ] Chọn phòng rẻ hơn → hiện "KTX hoàn trả" + công thức với số **dương** (dùng `Math.abs`), không hiện dấu trừ.
- [ ] Chọn phòng cùng giá → chỉ hiện "Không phát sinh chênh lệch giá phòng.", không có dòng giải thích.
- [ ] Đổi sang phòng khác trong lúc đang tải → khối hiển thị đúng phòng vừa chọn (đã có cờ `cancelled` trong `useEffect`, đừng bỏ).
- [ ] Sinh viên hết kỳ (`remainingMonths = 0`) → hiện ghi chú kỳ đã kết thúc, không hiện công thức.
- [ ] Đổi ngôn ngữ vi ↔ en → mọi dòng mới đổi theo.
- [ ] Số tiền ở modal **bằng** số `priceDifferenceAmount`/`refundAmount` mà BQL thấy khi duyệt yêu cầu đó (cùng công thức).
- [ ] Mở modal từ trang nhận phòng (`CheckInPage`) và trang "Yêu cầu của tôi" (`StudentRequestsPage`) — cả hai dùng chung `RoomTransferFields` nên đều phải hiển thị đúng.
- [ ] Response từ BE cũ (thiếu field mới) không làm crash: field mới là `undefined` → coi như `null`, không hiện dòng giải thích.

## 6. Lưu ý khi chạy thử

- BE cần được **khởi động lại** với code mới thì response mới có các field bổ sung.
- Sinh viên dùng để test phải có hồ sơ lưu trú hiện tại và ít nhất một biên bản nhận phòng đăng ký (mọi trạng thái, kể cả chưa xác nhận nhận phòng). Nếu không, BE trả `remainingMonths = null` và số tiền `0`.
