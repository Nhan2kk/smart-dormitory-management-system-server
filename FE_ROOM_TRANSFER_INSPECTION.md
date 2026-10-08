# Chuyển phòng — bước kiểm tra tài sản phòng cũ

Trước đây BQL duyệt chuyển phòng mà không kiểm tra tài sản phòng cũ (web gửi `assetEvaluations: []`, BE coi mọi tài
sản là "ok"). Nay luồng chuyển phòng có bước hẹn & kiểm tra giống trả phòng.

## Luồng trạng thái

```text
pending ──accept──▶ inspection_scheduled ──inspection──▶ inspected ──approve──▶ approved | awaiting_settlement
   └──────────────────────┴──────────────── reject ─────────┘
```

| Trạng thái | Ý nghĩa | Hành động BQL |
|---|---|---|
| `pending` | Sinh viên vừa gửi, kèm ngày đề xuất kiểm tra | Tiếp nhận & chốt ngày (`accept`) / Từ chối |
| `inspection_scheduled` | Đã hẹn ngày kiểm tra phòng cũ | Kiểm tra tài sản (`inspection`) / Từ chối |
| `inspected` | Đã kiểm tra, ghi nhận đền bù (chưa lập hoá đơn) | Phê duyệt (`approve`) / Từ chối |

`approve` chỉ nhận yêu cầu `inspected` (`409` nếu chưa kiểm tra). Hoá đơn đền bù (sinh viên chịu) được lập lúc duyệt,
cùng hoá đơn chênh lệch giá — yêu cầu bị từ chối sau khi kiểm tra không để lại hoá đơn. Sinh viên chỉ có tối đa 1 yêu
cầu ở nhóm `pending`/`inspection_scheduled`/`inspected`.

## API

Sinh viên — `preferredInspectionDate` (yyyy-MM-dd, từ hôm nay theo giờ VN) **bắt buộc** ở cả 2 cách tạo:

- `POST /student/room-transfer-requests` — body cũ + `preferredInspectionDate`
- `POST /student/check-in/{id}/room-transfer-request` — body cũ + `preferredInspectionDate`

Ngày không hợp lệ → `400`, `code: "INSPECTION_DATE_INVALID"`.

BQL (`chuyen_phong.xu_ly`):

| API | Body |
|---|---|
| `PUT /management/room-transfer-requests/{id}/accept` | `{ inspectionDate, note? }` |
| `GET /management/room-transfer-requests/{id}/asset-checklist` | — (tài sản phòng cũ + hư hại đã báo lúc nhận phòng) |
| `PUT /management/room-transfer-requests/{id}/inspection` | `{ note?, assetEvaluations: AssetInspectionItem[] }` |
| `PUT /management/room-transfer-requests/{id}/approve` | `{ note?, refunded?, refundProofAttachmentIds?, refundNote? }` — `assetEvaluations` bị bỏ qua |

`AssetInspectionItem` giữ nguyên như trước (`assetId`, `status`, `issueType`, `note`, `evidenceAttachmentIds`,
`costAmount`, `costResponsibility`). `price-preview` và `reject` dùng được ở cả 3 trạng thái chưa duyệt.

## Response mới

`RoomTransferRequestResponse` thêm `preferredInspectionDate`, `inspectionDate`, `inspectionScheduledBy`,
`inspectionScheduledAt`, `inspectionCompletedBy`. `history` thêm mốc `inspection_scheduled` và `inspected`.

## Migration

`src/main/resources/database/room_transfer_inspection_schema.sql` (cột mới + CHECK constraint `status`). Phần CHECK
constraint cũng được chạy lại trong `seed.sql` mỗi lần khởi động vì `ddl-auto=update` không tự cập nhật constraint.
Yêu cầu cũ đang `pending` phải đi qua `accept` → `inspection` trước khi duyệt.
