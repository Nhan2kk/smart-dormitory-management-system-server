# Mô tả test: Lịch chốt, hạn đóng và xử lý chậm đóng điện nước phòng

- **Ngày test:** 17/10/2026
- **Phiên bản:** plan bản 3 + các sửa sau review (xem `PLAN_ROOM_UTILITY_VIOLATION_POLICY.md`, mục 7)
- **Môi trường:**
  - Test tự động: JUnit 5 + Mockito, H2 trong bộ nhớ, không kết nối DB thật.
  - Test giao diện: bản đã deploy `https://sdms.duckdns.org`, tài khoản ADMIN và tài khoản sinh viên (Hồ Quang Nhân, phòng A102), **chỉ xem, không lưu dữ liệu**.
- **Múi giờ:** mọi mốc tính theo giờ Việt Nam (UTC+7).

## 1. Tổng hợp kết quả

| Phần | Số ca | Đạt | Lỗi |
|---|---|---|---|
| Tính hạn đóng và các mốc (`BillMilestoneCalculatorTests`) | 8 | 8 | 0 |
| Cấu hình lịch chốt (`RoomUtilityScheduleServiceTests`) | 8 | 8 | 0 |
| Giai đoạn, nhắc nhở, ghi lỗi, kỷ luật (`RoomUtilityEscalationServiceTests`) | 16 | 16 | 0 |
| Phát hành, thanh toán, đại diện (`RoomUtilityServiceTests`) | 30 | 30 | 0 |
| Scheduler (`RoomUtilitySchedulerTests`) | 1 | 1 | 0 |
| **Tổng test tự động** | **63** | **63** | **0** |
| Test giao diện trên bản deploy: BQL | 9 | 9 | 0 |
| Test giao diện trên bản deploy: sinh viên | 5 | 5 | 0 |

Lệnh chạy:

```bash
./mvnw -o clean test -Dtest='BillMilestoneCalculatorTests,RoomUtilityScheduleServiceTests,RoomUtilityEscalationServiceTests,RoomUtilityServiceTests,RoomUtilitySchedulerTests'
```

## 2. Test tự động

### 2.1. Tính hạn đóng và các mốc

| Mã | Tình huống | Dữ liệu vào | Kết quả mong đợi | KQ |
|---|---|---|---|---|
| M01 | Hạn trong cùng tháng chốt | Chốt 00:00 01/11, hạn ngày 10 | Hạn 23:59 10/11 | Đạt |
| M02 | Hạn không sau ngày chốt thì sang tháng sau | Chốt 25/11, hạn ngày 5; chốt 10/11, hạn ngày 10 | 05/12; 10/12 | Đạt |
| M03 | Tháng ngắn | Hạn ngày 31, tháng 02/2027 | 23:59 28/02/2027 | Đạt |
| M04 | Phát hành trễ vẫn đủ thời gian tối thiểu | Chốt 01/11, phát hành 10:00 09/11, tối thiểu 3 ngày | Hạn 23:59 12/11 | Đạt |
| M05 | Cấu hình cũ (hạn = ngày chốt + số ngày) | Chốt 25/11, `paymentDays` = 10 | 23:59 05/12 | Đạt |
| M06 | Các mốc từ hạn đóng | Hạn 23:59 10/11, mặc định | Nhắc 07/11, cảnh báo cuối 13/11, hết ân hạn 15/11, kỷ luật 10/12 (đều 23:59) | Đạt |
| M07 | Số ngày quá hạn theo ngày lịch | Hạn 23:59 10/11 | 23:00 10/11 → 0; 00:01 11/11 → 1; 23:59 15/11 → 5 | Đạt |
| M08 | Thông báo lỗi cấu hình bằng tiếng Việt | Hạn ngày 3, nhắc trước 72 giờ | Báo lỗi "nhắc sắp hết hạn…" | Đạt |

### 2.2. Cấu hình lịch chốt

| Mã | Tình huống | Kết quả mong đợi | KQ |
|---|---|---|---|
| C01 | Xem trước cấu hình theo IUH, tháng 11/2026 | Chốt 01/11 00:00, nhắc 07/11, hạn 10/11, nhắc nợ đầu 11/11 08:00, cảnh báo cuối 13/11, ghi lỗi 15/11, kỷ luật 10/12; 9 ngày để đóng | Đạt |
| C02 | Lưu cấu hình | Lưu đủ mọi trường; cột cũ `paymentDays` ≥ 9 | Đạt |
| C03 | Từ chối cấu hình sai | Nhắc trước dài hơn khoảng chốt→hạn; cảnh báo cuối ngoài ân hạn; kỷ luật không sau ân hạn; hiệu lực ở quá khứ → đều bị từ chối, không lưu | Đạt |
| C04 | Sinh viên không được cấu hình | Bị từ chối | Đạt |
| C05 | Chưa có cấu hình | Quy định cho sinh viên dùng mặc định (hạn ngày 10, ân hạn 5 ngày) | Đạt |
| C06 | **Đổi lịch từ ngày 1 sang ngày 20** khi kỳ 01/11 chưa chốt | Chốt 01/11 (lịch cũ) trước, rồi mới tới 20/11 | Đạt |
| C07 | Mốc chỉ hợp lệ khi phiên bản của nó đang hiệu lực | Lịch mới hiệu lực 25/11: không chốt 20/11; mốc kế tiếp là 20/12 | Đạt |
| C08 | Tự động phát hành theo mốc của từng phiên bản | Phát hành kỳ 01/09 của lịch cũ (không nhảy sang 20/09) | Đạt |

### 2.3. Giai đoạn, nhắc nhở, ghi lỗi, kỷ luật

Hóa đơn mẫu: hạn 23:59 10/11/2026, cấu hình mặc định, phòng 2 thành viên s1 (trưởng phòng) và s2.

| Mã | Tình huống | Kết quả mong đợi | KQ |
|---|---|---|---|
| E01 | Hóa đơn đã đóng | Không nhắc, không ghi lỗi; giai đoạn `PAID` | Đạt |
| E02 | Nhắc sắp hết hạn | Trước 72 giờ: chưa nhắc. Khi tới mốc: nhắc đúng 1 lần, giai đoạn `DUE_SOON` | Đạt |
| E03 | Quá hạn | Trạng thái `OVERDUE`, mọi thành viên được đóng, báo phòng và BQL một lần | Đạt |
| E04 | Nhắc nợ hằng ngày | 07:59 11/11 chưa nhắc; 08:00 11/11 nhắc; cùng ngày không nhắc lại; 12/11 nhắc tiếp | Đạt |
| E05 | Cảnh báo cuối | 23:59 13/11 gửi, nêu giờ ghi lỗi, nhắc gửi báo cáo, có nói tạm ngưng | Đạt |
| E06 | Hết ân hạn, không có báo cáo | Ghi lỗi cả s1 và s2 (`ROOM_UNPAID`, quá hạn 5 ngày), đề nghị tạm ngưng; quét lại không ghi trùng | Đạt |
| E07 | Tắt tạm ngưng trong cấu hình | Vẫn ghi lỗi, không đề nghị tạm ngưng | Đạt |
| E08 | Còn báo cáo chờ xét lúc hết ân hạn | Hoãn ghi lỗi, nhắc BQL hằng ngày; BQL chấp nhận → chỉ ghi lỗi trưởng phòng | Đạt |
| E09 | Báo cáo thành viên không góp tiền được chấp nhận | Chỉ ghi lỗi s2 (`MEMBER_NOT_CONTRIBUTED`) | Đạt |
| E10 | Báo cáo bị bác bỏ | Bỏ qua báo cáo, ghi lỗi cả phòng | Đạt |
| E11 | Quá hạn 30 ngày | 23:59 10/12 đề nghị kỷ luật cả phòng (1 lần) | Đạt |
| E12 | Tái phạm theo sinh viên | s1 có 3 lỗi còn hiệu lực → đề nghị kỷ luật; s2 có 2 lỗi + 1 lỗi đã thu hồi → không | Đạt |
| E13 | Server tắt qua nhiều mốc | Lần quét sau xử lý liền: quá hạn + ghi lỗi; bỏ cảnh báo cuối đã mất ý nghĩa | Đạt |
| E14 | Hóa đơn cũ chưa có mốc | Tự tính mốc từ hạn sẵn có, ghi snapshot cấu hình | Đạt |
| E15 | Ngưỡng tái phạm theo phiên bản đã chụp trên hóa đơn | Dùng ngưỡng 2 lỗi đã chụp dù cấu hình sau đổi thành 5 | Đạt |
| E16 | Hóa đơn chốt khi chưa có cấu hình (`DEFAULT`) | Luôn dùng mặc định, không tra cấu hình tạo sau | Đạt |

### 2.4. Phát hành và thanh toán (các ca chính)

| Mã | Tình huống | Kết quả mong đợi | KQ |
|---|---|---|---|
| P01 | Phát hành từ số đo đầy đủ | Tiền 105.000 ₫, lưu snapshot thành viên/giá/mốc, giai đoạn `IN_TERM`, mỗi người 53.000 ₫ (tham khảo) | Đạt |
| P02 | Thiếu số đo công tơ | Không phát hành, không lùi mốc chốt | Đạt |
| P03 | Phát hành lại cùng kỳ | Trả về hóa đơn cũ, không tính lại | Đạt |
| P04 | Thành viên thường tạo QR trước hạn | Bị từ chối | Đạt |
| P05 | Đã quá hạn, thành viên thường tạo QR | Được phép, toàn bộ số tiền | Đạt |
| P06 | Chuyển khoản sai số tiền / trả trùng | Không đánh dấu đã trả, đưa vào đối soát | Đạt |
| P07 | Thu tiền mặt | Bắt buộc số biên lai và chứng từ, người nộp thuộc phòng; giai đoạn `PAID` | Đạt |
| P08 | Lọc theo giai đoạn và trạng thái dịch vụ | Chỉ ra hóa đơn đúng bộ lọc | Đạt |

## 3. Test giao diện trên bản deploy

### 3.1. Phía BQL (ADMIN)

Tài khoản ADMIN, chỉ đổi ô để xem trước, **không bấm Lưu, không phát hành, không thu tiền**.

| Mã | Màn hình | Thao tác | Kết quả quan sát | KQ |
|---|---|---|---|---|
| U01 | Cấu hình giá điện nước → Lịch chốt | Mở trang | Có 5 nhóm (Chốt chỉ số, Hạn đóng, Nhắc nhở, Ân hạn và ghi lỗi, Kỷ luật), mỗi ô có giải thích. Dòng "Chưa có cấu hình nào được lưu…" vì production chưa có phiên bản nào | Đạt |
| U02 | Xem trước mặc định, tháng 10/2026 | Không đổi gì | Chốt 00:00 01/10, nhắc 23:59 07/10, hạn 23:59 10/10, nhắc nợ 08:00 11/10, cảnh báo cuối 23:59 13/10, ghi lỗi 23:59 15/10, kỷ luật 23:59 09/11; 9 ngày để đóng | Đạt |
| U03 | Hạn sang tháng sau | Chốt ngày 25, hạn ngày 5 | Chốt 25/10, hạn 23:59 05/11, ghi lỗi 10/11; 11 ngày để đóng | Đạt |
| U04 | Tháng ngắn | Hạn "Ngày cuối tháng", tháng mẫu 02/2027 | Hạn 23:59 28/02/2027; 27 ngày để đóng | Đạt |
| U05 | Lỗi kiểm tra ngay trên form | Ân hạn 2 ngày, cảnh báo cuối 48 giờ | Hiện "Cảnh báo cuối phải ít hơn 48 giờ (ân hạn × 24)", nút Lưu bị khóa | Đạt |
| U06 | Lỗi chỉ server phát hiện | Nhắc trước hạn 300 giờ | Toast: "Thời gian nhắc sắp hết hạn (300 giờ) phải ngắn hơn khoảng từ lúc chốt tới hạn đóng (239 giờ ở tháng ngắn nhất)" (API trả 409) | Đạt |
| U07 | Thanh toán → Hóa đơn điện nước phòng | Mở trang | Bộ lọc Phòng, Giai đoạn (8 giai đoạn), "Chỉ phòng quá hạn còn nợ"; bảng có cột Giai đoạn, Mốc tiếp theo, Dịch vụ điện nước, Báo cáo. Production chưa có hóa đơn nào | Đạt |
| U08 | 5 tab của BQL | Bấm lần lượt | Hóa đơn / Báo cáo chờ xét / Tạm ngưng dịch vụ / Đề nghị kỷ luật / Lỗi vi phạm đều mở được, hiện đúng trạng thái trống, không lỗi console (ngoài 409 của U06) | Đạt |
| U09 | Chọn phòng A101 | Chọn trong bộ lọc Phòng | Hiện người đại diện (Hồ Kim Hạnh), form "Khởi tạo mốc đầu kỳ" vì phòng chưa có mốc chốt | Đạt |

### 3.2. Phía sinh viên

Tài khoản sinh viên Hồ Quang Nhân, phòng A102 (trưởng phòng là Trương Công Danh, sinh viên test không phải trưởng phòng). Kiểm tra trên khung trình duyệt của app, lần lượt sau phía BQL. Hai tài khoản không đăng nhập song song được vì web lưu phiên ở `localStorage`, các tab dùng chung một phiên.

| Mã | Màn hình | Thao tác | Kết quả quan sát | KQ |
|---|---|---|---|---|
| S01 | Điện nước → Hóa đơn điện nước phòng | Mở trang | Trang mở được, không lỗi; bảng có cột Giai đoạn, Mốc tiếp theo, Dịch vụ điện nước. Chưa có hóa đơn: "Chưa có hóa đơn điện nước" | Đạt |
| S02 | Mục "Quy định đóng tiền điện nước" | Mở mục | Ghi "BQL chưa cấu hình lịch riêng, đang áp dụng mặc định theo quy định KTX" và 9 dòng quy định có ngày giờ cụ thể của kỳ 10/2026: chốt 00:00 01/10, hạn 23:59 10/10, nhắc từ 23:59 07/10 (trước 72 giờ), nhắc nợ 08:00 mỗi ngày, ân hạn 5 ngày tới 23:59 15/10, ghi lỗi, đề nghị tạm ngưng, kỷ luật 23:59 09/11 hoặc 3 lỗi/12 tháng | Đạt |
| S03 | Đối chiếu với phía BQL | So với U02 | Các mốc **trùng khớp** với bảng xem trước phía BQL cùng tháng 10/2026 | Đạt |
| S04 | Khung người đại diện | Xem | "Người đại diện: Trương Công Danh"; lịch sử có "17/10/2026 12:51 · BQL chỉ định · Trương Công Danh". Không hiện nút đề nghị bàn giao vì sinh viên test không phải trưởng phòng | Đạt |
| S05 | API sinh viên | Gọi `/mine`, `/policy`, `/violations` bằng phiên đang đăng nhập | Đều 200: phòng A102 với 4 thành viên, `lastClosedAt = null` (chưa khởi tạo mốc); quy định `schedule = null` (mặc định); không có lỗi vi phạm | Đạt |

## 4. Phát hiện

| # | Mức | Mô tả | Đề xuất |
|---|---|---|---|
| F1 | Thấp (giao diện) | Khi server từ chối cấu hình đang nhập (U06), bảng "Xem trước các mốc" **vẫn giữ kết quả lần trước**, không khớp với form. Toast có báo lỗi nhưng dễ bị bỏ qua | **Đã sửa (chưa deploy):** khi server từ chối, bảng bị ẩn và thay bằng dòng "Cấu hình chưa hợp lệ nên chưa tính được các mốc: …"; kết quả của lần gọi cũ bị bỏ qua nếu form đã đổi |
| F3 | Thấp (giao diện) | Mục quy định của sinh viên ghi "Ví dụ kỳ chốt tháng 2026-10" (định dạng máy) thay vì "10/2026" | **Đã sửa (chưa deploy):** web hiện "tháng 10 năm 2026" / "October 2026", mobile hiện "10/2026" |
| F2 | Lưu ý vận hành | Production **chưa lưu phiên bản cấu hình nào** và phòng A101 **chưa khởi tạo mốc đầu kỳ**, nên hệ thống chưa thể phát hành hóa đơn tự động | BQL lưu cấu hình (hiệu lực từ thời điểm tới) và khởi tạo mốc đầu kỳ cho từng phòng |

## 5. Chưa test được trên bản deploy

Các bước dưới đây ghi dữ liệu thật hoặc cần chờ nhiều ngày, nên mới chỉ kiểm bằng test tự động (mục 2):
- Lưu cấu hình, khởi tạo mốc đầu kỳ, xem trước và phát hành hóa đơn từ số đo IoT thật.
- Chuyển giai đoạn theo thời gian thật (nhắc 72 giờ, quá hạn, nhắc hằng ngày, ghi lỗi sau 5 ngày, kỷ luật sau 30 ngày).
- Thanh toán QR qua SePay, thu tiền mặt.
- Báo cáo của sinh viên, BQL xét báo cáo, tạm ngưng / khôi phục dịch vụ.
- Giao diện sinh viên khi có hóa đơn: banner theo giai đoạn, dòng thời gian, số tiền mỗi người, nút báo cáo, rút báo cáo (cần hóa đơn thật).
- Ứng dụng mobile.

**Gợi ý test end-to-end** trên DB staging hoặc một phòng thử:
1. Lưu cấu hình ngắn: hạn sau chốt 1 ngày, nhắc trước 1 giờ, ân hạn 1 ngày, cảnh báo cuối trước 1 giờ, kỷ luật sau 2 ngày.
2. Khởi tạo mốc đầu kỳ và phát hành một hóa đơn.
3. Theo dõi các giai đoạn đổi theo thời gian thật trong khoảng 3 ngày.
