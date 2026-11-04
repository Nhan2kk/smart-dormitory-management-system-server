package fit.se.smartdormitorymanagementsystemserver.security;

/** Stable authority codes shared by endpoint policies and the access-control API. */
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
    public static final String FACILITY_READ = "co_so_vat_chat.xem";
    public static final String FACILITY_MANAGE = "co_so_vat_chat.quan_ly";
    public static final String ASSET_READ = "tai_san.xem";
    public static final String ASSET_MANAGE = "tai_san.quan_ly";
    public static final String RESIDENCY_READ = "ho_so_cu_tru.xem";
    public static final String REGISTRATION_READ = "dang_ky.xem";
    public static final String REGISTRATION_PROCESS = "dang_ky.xu_ly";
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
    public static final String REGULATION_READ = "noi_quy.xem";
    public static final String REGULATION_MANAGE = "noi_quy.quan_ly";
    public static final String REPORT_READ = "bao_cao.xem";
    public static final String REPORT_EXPORT = "bao_cao.xuat_du_lieu";
    public static final String IOT_READ = "iot.xem";
    public static final String IOT_MANAGE = "iot.quan_ly";
    public static final String UTILITY_TARIFF_READ = "gia_dien_nuoc.xem";
    public static final String UTILITY_TARIFF_MANAGE = "gia_dien_nuoc.quan_ly";
    public static final String AI_READ = "ai.xem";
    public static final String AI_CONFIGURE = "ai.cau_hinh";
    public static final String ACCESS_CONTROL_MANAGE = "phan_quyen.quan_ly";
    public static final String AUDIT_LOG_READ = "nhat_ky_he_thong.xem";
}
