package fit.se.smartdormitorymanagementsystemserver.security;

/**
 * Mã quyền dùng chung cho kiểm tra quyền ở API và màn phân quyền. Mỗi màn quản trị có cụm quyền riêng
 * (xem, quản lý/xử lý...), nhóm hiển thị khai báo ở PermissionCatalog.
 */
public final class PermissionCodes {
    public static final String CHAT_USE = "tin_nhan.su_dung";
    public static final String CHAT_READ = "tin_nhan.xem";
    public static final String CHAT_REPLY = "tin_nhan.tra_loi";
    /** Lớp hằng số, không tạo đối tượng. */
    private PermissionCodes() {}

    public static final String DASHBOARD_READ = "bang_dieu_khien.xem";
    public static final String STUDENT_READ = "sinh_vien.xem";
    public static final String STUDENT_UPDATE = "sinh_vien.cap_nhat";
    public static final String STUDENT_EXPORT = "sinh_vien.xuat_du_lieu";
    public static final String BUILDING_READ = "toa_nha.xem";
    public static final String BUILDING_MANAGE = "toa_nha.quan_ly";
    public static final String FLOOR_READ = "tang.xem";
    public static final String FLOOR_MANAGE = "tang.quan_ly";
    public static final String ROOM_READ = "phong.xem";
    public static final String ROOM_MANAGE = "phong.quan_ly";
    public static final String ASSET_READ = "tai_san.xem";
    public static final String ASSET_MANAGE = "tai_san.quan_ly";
    public static final String RESIDENCY_READ = "ho_so_cu_tru.xem";
    public static final String REGISTRATION_READ = "dang_ky.xem";
    public static final String REGISTRATION_PROCESS = "dang_ky.xu_ly";
    public static final String REGISTRATION_DESK = "dang_ky.dang_ky_ho";
    public static final String REGISTRATION_CAMPAIGN_READ = "dot_dang_ky.xem";
    public static final String REGISTRATION_CAMPAIGN_MANAGE = "dot_dang_ky.quan_ly";
    public static final String CHECK_IN_READ = "nhan_phong.xem";
    public static final String CHECK_IN_PROCESS = "nhan_phong.xu_ly";
    public static final String ROOM_TRANSFER_READ = "chuyen_phong.xem";
    public static final String ROOM_TRANSFER_PROCESS = "chuyen_phong.xu_ly";
    public static final String ROOM_CHECKOUT_READ = "tra_phong.xem";
    public static final String ROOM_CHECKOUT_PROCESS = "tra_phong.xu_ly";
    public static final String MAINTENANCE_READ = "bao_tri.xem";
    public static final String MAINTENANCE_PROCESS = "bao_tri.xu_ly";
    public static final String NOTIFICATION_READ = "thong_bao.xem";
    public static final String NOTIFICATION_SEND = "thong_bao.gui";
    public static final String NOTIFICATION_MANAGE = "thong_bao.quan_ly";
    public static final String BILL_READ = "hoa_don.xem";
    public static final String BILL_MANAGE = "hoa_don.quan_ly";
    public static final String ROOM_UTILITY_BILL_READ = "hoa_don_dien_nuoc.xem";
    public static final String ROOM_UTILITY_BILL_MANAGE = "hoa_don_dien_nuoc.quan_ly";
    public static final String REFUND_LOG_READ = "nhat_ky_hoan_tien.xem";
    public static final String REGULATION_READ = "noi_quy.xem";
    public static final String REGULATION_MANAGE = "noi_quy.quan_ly";
    public static final String REPORT_ROOM_READ = "bao_cao_phong.xem";
    public static final String REPORT_ROOM_EXPORT = "bao_cao_phong.xuat_du_lieu";
    public static final String REPORT_OCCUPANCY_READ = "bao_cao_cong_suat.xem";
    public static final String REPORT_OCCUPANCY_EXPORT = "bao_cao_cong_suat.xuat_du_lieu";
    public static final String REPORT_UTILITY_READ = "bao_cao_dien_nuoc.xem";
    public static final String REPORT_UTILITY_EXPORT = "bao_cao_dien_nuoc.xuat_du_lieu";
    public static final String REPORT_DEBT_READ = "bao_cao_cong_no.xem";
    public static final String REPORT_DEBT_EXPORT = "bao_cao_cong_no.xuat_du_lieu";
    public static final String REPORT_REVENUE_READ = "bao_cao_doanh_thu.xem";
    public static final String REPORT_REVENUE_EXPORT = "bao_cao_doanh_thu.xuat_du_lieu";
    public static final String IOT_READ = "iot.xem";
    public static final String IOT_MANAGE = "iot.quan_ly";
    public static final String UTILITY_INFO_READ = "thong_tin_dien_nuoc.xem";
    public static final String UTILITY_TARIFF_READ = "gia_dien_nuoc.xem";
    public static final String UTILITY_TARIFF_MANAGE = "gia_dien_nuoc.quan_ly";
    public static final String AI_READ = "ai.xem";
    public static final String AI_ALERT_PROCESS = "ai.xu_ly";
    public static final String ANOMALY_MODEL_READ = "model_ai.xem";
    public static final String ANOMALY_MODEL_RETRAIN = "model_ai.huan_luyen";
    public static final String AI_CONFIGURE = "ai.cau_hinh";
    public static final String ACCESS_CONTROL_MANAGE = "phan_quyen.quan_ly";
    public static final String AUDIT_LOG_READ = "nhat_ky_he_thong.xem";
}
