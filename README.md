<div align="center">

<img src=".github/assets/sdms-logo.png" alt="SDMS logo" width="120" />

# Smart Dormitory Management System

### Hệ thống quản lý ký túc xá thông minh — Máy chủ nghiệp vụ

Bộ não của SDMS — quản lý nghiệp vụ, phân quyền và dữ liệu cho toàn bộ hệ sinh thái.

<p>
  <img src="https://img.shields.io/badge/Java-21-007396?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21" />
  <img src="https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot 4.1" />
  <img src="https://img.shields.io/badge/PostgreSQL-Supabase-4169E1?style=for-the-badge&logo=postgresql&logoColor=white" alt="PostgreSQL Supabase" />
  <img src="https://img.shields.io/badge/MongoDB-Atlas-47A248?style=for-the-badge&logo=mongodb&logoColor=white" alt="MongoDB Atlas" />
  <img src="https://img.shields.io/badge/Redis-7.4-DC382D?style=for-the-badge&logo=redis&logoColor=white" alt="Redis 7.4" />
  <img src="https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white" alt="Docker Compose" />
</p>

[Giới thiệu](#gioi-thieu) · [Điểm nổi bật](#diem-noi-bat) · [Chức năng](#chuc-nang) · [Kiến trúc](#kien-truc) · [Hệ sinh thái](#he-sinh-thai) · [Công nghệ](#cong-nghe)

</div>

---

<a id="gioi-thieu"></a>

## Giới thiệu

**SDMS – Smart Dormitory Management System** là hệ thống quản lý ký túc xá thông minh, số hóa toàn bộ vòng đời lưu trú của sinh viên: từ **đăng ký, xếp phòng, nhận phòng, đóng tiền, theo dõi điện nước** cho đến **chuyển phòng, trả phòng và hoàn tiền**. Hệ thống kết hợp **thiết bị IoT** đo điện nước tại từng phòng và **trí tuệ nhân tạo** để tự động hóa vận hành, phát hiện sớm sự cố và hỗ trợ sinh viên 24/7.

Repository này là **máy chủ nghiệp vụ trung tâm** của SDMS. Mọi quy trình — từ đăng ký, thanh toán, chốt điện nước đến xử lý sự cố — đều được điều phối tại đây, sau đó phục vụ cho ứng dụng web, ứng dụng di động và kết nối với dịch vụ IoT, dịch vụ AI.

<a id="diem-noi-bat"></a>

## Điểm nổi bật

<table>
<tr>
<td width="50%" valign="top">

**Kiến trúc Modular Monolith**<br/>
12 phân hệ nghiệp vụ tách biệt rõ ràng, dễ mở rộng và bảo trì.

</td>
<td width="50%" valign="top">

**Thanh toán tự động**<br/>
Thanh toán bằng QR ngân hàng, tự xác nhận và đối soát giao dịch.

</td>
</tr>
<tr>
<td width="50%" valign="top">

**Tự động hóa vận hành**<br/>
Chốt điện nước, phát hành hóa đơn, nhắc hạn và đóng yêu cầu theo lịch.

</td>
<td width="50%" valign="top">

**An toàn & kiểm soát**<br/>
Phân quyền chi tiết, nhật ký kiểm toán, giới hạn tần suất truy cập.

</td>
</tr>
</table>

<a id="doi-tuong"></a>

## Đối tượng sử dụng

| Vai trò | Công việc chính trên hệ thống |
|---|---|
| **Ban quản lý (BQL)** | Điều hành ký túc xá, mở đợt đăng ký, duyệt hồ sơ, cấu hình giá, theo dõi doanh thu và báo cáo |
| **Nhân viên** | Xử lý yêu cầu sửa chữa, kiểm tra phòng, xác minh sự cố IoT, hỗ trợ sinh viên |
| **Sinh viên** | Đăng ký ở, đóng tiền, theo dõi điện nước, gửi yêu cầu, trò chuyện với nhân viên và trợ lý AI |

<a id="chuc-nang"></a>

## Chức năng chính

| Phân hệ | Chức năng |
|---|---|
| **Tài khoản & phân quyền** | Đăng nhập, đổi mật khẩu, khôi phục mật khẩu bằng mã OTP qua email; phân quyền theo vai trò và từng chức năng; nhật ký thay đổi quyền |
| **Đăng ký ký túc xá** | Đợt đăng ký theo đối tượng, tòa nhà, chỉ tiêu; nộp đơn, giữ chỗ giường, hủy đơn; thanh toán phí bằng QR; nhắc hạn tự động |
| **Lưu trú** | Nhận phòng kèm kiểm tra tài sản; chuyển phòng có xem trước chênh lệch giá; trả phòng, tất toán và hoàn tiền; hồ sơ lưu trú, trưởng phòng |
| **Thanh toán & công nợ** | Hóa đơn tiền phòng, điện nước, phát sinh; thanh toán QR; đối soát tự động; sổ cái thanh toán; lịch sử hoàn tiền |
| **Điện nước theo phòng** | Biểu giá theo thời kỳ; lịch chốt chỉ số tự động; kiểm tra điều kiện chốt và cảnh báo khi chốt thất bại; phát hành hóa đơn; báo cáo tiêu thụ |
| **Cơ sở vật chất** | Tòa nhà, tầng, phòng, giường và chỗ trống; nhập dữ liệu hàng loạt từ Excel; tài sản và lịch sử bảo trì |
| **Bảo trì & hỗ trợ** | Yêu cầu sửa chữa và theo dõi tiến độ; trò chuyện trực tiếp giữa sinh viên và nhân viên |
| **IoT & sự cố** | Nhận số đo điện nước từ thiết bị tại phòng; quản lý thiết bị; tiếp nhận cảnh báo, phân công và xử lý sự cố |
| **Thông báo** | Thông báo chung và cá nhân theo thời gian thực; thông báo đẩy trên trình duyệt; gửi email |
| **Trợ lý AI** | Hỏi đáp nội quy dựa trên tài liệu chính thức; tra cứu thông tin cá nhân đúng quyền; quản lý tài liệu và cấu hình trợ lý |
| **Báo cáo & kiểm toán** | Bảng điều khiển cho BQL; xuất báo cáo Excel; nhật ký kiểm toán mọi thao tác quan trọng |
| **Tác vụ định kỳ & giám sát** | Lịch chạy tự động cho các nghiệp vụ; giới hạn tần suất truy cập; giám sát tình trạng hệ thống |

<a id="kien-truc"></a>

## Kiến trúc tổng thể

Máy chủ nghiệp vụ nằm trong hệ sinh thái SDMS như sau *(khối tô đậm là repository này)*:

```mermaid
flowchart LR
    SV([Sinh viên])
    QL([BQL / Nhân viên])
    WEB[Ứng dụng Web]
    MOB[Ứng dụng Di động]
    SRV[Máy chủ nghiệp vụ]
    IOT[Dịch vụ IoT]
    AI[Dịch vụ AI]
    DEV[Thiết bị đo tại phòng]

    QL --> WEB
    SV --> WEB
    SV --> MOB
    WEB --> SRV
    MOB --> SRV
    DEV --> SRV
    SRV <--> IOT
    IOT --> AI
    SRV --> AI

    classDef current fill:#0d1e4c,stroke:#0d1e4c,color:#ffffff,font-weight:bold
    classDef other fill:#eef2fb,stroke:#9aa8c7,color:#0d1e4c
    class WEB,MOB,SRV,IOT,AI,DEV other
    class SRV current
```

<a id="he-sinh-thai"></a>

## Hệ sinh thái SDMS

| Thành phần | Repository | Vai trò |
|---|---|---|
| Ứng dụng Web | [smart-dormitory-management-system](https://github.com/Nhan2kk/smart-dormitory-management-system) | Trang quản trị cho BQL, nhân viên và cổng thông tin sinh viên |
| **Máy chủ nghiệp vụ** | **smart-dormitory-management-system-server** *(repository này)* | Xử lý nghiệp vụ, phân quyền và dữ liệu trung tâm |
| Ứng dụng Di động | [smart-dormitory-management-system-mobile](https://github.com/Nhan2kk/smart-dormitory-management-system-mobile) | Ứng dụng dành cho sinh viên trên Android, iOS |
| Dịch vụ IoT | [smart-dormitory-management-system-iot](https://github.com/Nhan2kk/smart-dormitory-management-system-iot) | Thiết bị đo tại phòng, xử lý số liệu và đánh giá rủi ro điện nước |
| Dịch vụ AI | [smart-dormitory-management-system-ai](https://github.com/Nhan2kk/smart-dormitory-management-system-ai) | Trợ lý nội quy, tra cứu theo quyền và phát hiện bất thường |

<a id="cong-nghe"></a>

## Công nghệ sử dụng

| Hạng mục | Công nghệ |
|---|---|
| Ngôn ngữ | Java 21 |
| Framework | Spring Boot 4.1 · Spring Security |
| Cơ sở dữ liệu | PostgreSQL (Supabase) · MongoDB Atlas |
| Bộ nhớ đệm & giới hạn truy cập | Redis 7.4 |
| Thời gian thực | WebSocket · STOMP · Web Push |
| Kết nối thiết bị | MQTT (Eclipse Mosquitto) |
| Lưu trữ tệp | Cloudinary |
| Thanh toán | SePay · VietQR |
| Báo cáo | Apache POI (Excel) |
| Triển khai | Docker · Nginx · Google Cloud · GitHub Actions |

---

<div align="center">

<img src=".github/assets/sdms-logo.png" alt="SDMS" width="40" />

**Smart Dormitory Management System**<br/>
<sub>Khóa luận tốt nghiệp · Hệ thống quản lý ký túc xá thông minh · 2026</sub>

</div>
