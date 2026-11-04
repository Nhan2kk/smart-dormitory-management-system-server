# Demo chat hỗ trợ

Import `chat.postman_collection.json` vào Postman. Đặt `baseUrl` (không dấu `/` cuối), `studentToken`, `staffToken`, `adminToken`, `otherEmployeeId` bằng tài khoản trên **môi trường test**. Không commit token thật.

1. Admin mở `/management/support-chat/settings`, nhập hotline thực tế, giờ làm việc và thêm các mẫu `/xetduyet`, `/dongtien`, `/traphong` (có request mẫu trong collection).
2. Admin cấp `tin_nhan.xem` + `tin_nhan.tra_loi` cho A/B/C; cấp thêm `bao_tri.xu_ly` để tạo yêu cầu bảo trì. D không có quyền chat. Người dùng đăng nhập/làm mới phiên để client cập nhật menu.
3. Sinh viên chưa có phòng mở nút Hỗ trợ (web góc phải/mobile nút giữa), chọn Nhắn ban quản lý. Nếu đang ngoài ca, gửi câu hỏi xét duyệt hai lần và kiểm tra chỉ có một tin SYSTEM ngoài giờ.
4. A mở hộp thư, lọc Chưa có phòng, nhận xử lý, dùng `/xetduyet` trả lời. SV thấy tên A, trạng thái gửi/đã xem; không thấy SĐT/email cá nhân của nhân viên.
5. Sinh viên đang có phòng gửi ảnh vòi nước rò. B nhận cuộc, ghi NOTE. Sinh viên gọi lịch sử và nghe realtime: không có NOTE. B tạo bảo trì, chọn tin có ảnh; kiểm tra yêu cầu đúng phòng/ảnh và tin SYSTEM có requestId.
6. A chuyển cuộc cho C kèm ghi chú. Ghi chú chỉ hiện phía nhân viên. Người khác trả lời phải xác nhận; gọi API bỏ `confirmOtherAssignee` phải nhận 409.
7. Đóng app/tab sinh viên để ngắt STOMP. C trả lời hai lần; chỉ một Notify CHAT chưa đọc được cập nhật. Mở Notify → đúng màn chat.
8. C đóng cuộc. Sinh viên đánh giá 5 sao, đánh giá lại nhận 409. Nhắn tiếp → OPEN, giữ lịch sử, cho phép đánh giá mới sau lần đóng tiếp theo. Admin xem thống kê.
9. D không thấy menu, gọi API quản lý nhận 403. Tài khoản SV gọi API quản lý nhận 403. Thu hồi quyền A: A ngừng nhận realtime; cuộc gán cho A được trả về Chưa nhận khi tải inbox.
10. Tắt/bật mạng, reconnect, trở lại foreground; so sánh dữ liệu với API. Gửi lại cùng `clientMessageId` kiểm tra chỉ một bản ghi, một lần tăng unread. Có thể chạy 2 request tạo conversation cùng lúc; unique studentId phải giữ một cuộc.

Collection tự lưu `conversationId`, `messageId` và `attachmentId` từ phản hồi. Request gửi lại sử dụng cùng biến UUID; dùng request “Tạo UUID mới” để bắt đầu tin khác. Upload ảnh dùng file cục bộ do người chạy chọn. Không có seed tự động ghi vào database thật.

Kiểm tra tự đóng: trên môi trường test đặt `autoCloseHours=1`, cập nhật thời gian tin staff trong dữ liệu test quá 1 giờ, giữ waitingSince=null, đợi job. Cuộc có tin SV mới đang chờ không được đóng. Phục hồi autoCloseHours=48 sau demo.
