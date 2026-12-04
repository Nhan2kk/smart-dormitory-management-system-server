package fit.se.smartdormitorymanagementsystemserver.security;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Danh mục quyền của hệ thống và quyền mặc định/được phép gán theo vai trò. */
public final class PermissionCatalog {
    /** Lớp tiện ích, không tạo đối tượng. */
    private PermissionCatalog() {}

    /** Một quyền: mã, nhóm, tên hiển thị và mô tả. */
    public record Definition(String code, String group, String name, String description) {}

    /** Danh mục quyền; mỗi nhóm ứng với một màn hình, theo thứ tự menu quản trị. */
    public static final List<Definition> ALL = List.of(
            permission(PermissionCodes.DASHBOARD_READ, "Tổng quan", "Xem tổng quan"),
            permission(PermissionCodes.CHAT_READ, "Chat hỗ trợ", "Xem hộp thư hỗ trợ"),
            permission(PermissionCodes.CHAT_REPLY, "Chat hỗ trợ", "Trả lời và xử lý cuộc trò chuyện"),
            permission(PermissionCodes.REGISTRATION_READ, "Danh sách đăng ký", "Xem đơn đăng ký"),
            permission(PermissionCodes.REGISTRATION_PROCESS, "Danh sách đăng ký", "Xử lý đơn đăng ký"),
            permission(PermissionCodes.REGISTRATION_DESK, "Danh sách đăng ký", "Đăng ký hộ sinh viên khi đợt đã đóng"),
            permission(PermissionCodes.CHECK_IN_READ, "Danh sách đăng ký", "Xem thông tin nhận phòng"),
            permission(PermissionCodes.CHECK_IN_PROCESS, "Danh sách đăng ký", "Xử lý nhận phòng"),
            permission(PermissionCodes.RESIDENCY_READ, "Hồ sơ lưu trú", "Xem hồ sơ lưu trú"),
            permission(PermissionCodes.ROOM_TRANSFER_READ, "Yêu cầu chuyển phòng", "Xem yêu cầu chuyển phòng"),
            permission(PermissionCodes.ROOM_TRANSFER_PROCESS, "Yêu cầu chuyển phòng", "Xử lý yêu cầu chuyển phòng"),
            permission(PermissionCodes.ROOM_CHECKOUT_READ, "Yêu cầu trả phòng", "Xem yêu cầu trả phòng"),
            permission(PermissionCodes.ROOM_CHECKOUT_PROCESS, "Yêu cầu trả phòng", "Xử lý yêu cầu trả phòng"),
            permission(PermissionCodes.MAINTENANCE_READ, "Yêu cầu hỗ trợ & bảo trì", "Xem yêu cầu hỗ trợ & bảo trì"),
            permission(PermissionCodes.MAINTENANCE_PROCESS, "Yêu cầu hỗ trợ & bảo trì", "Xử lý yêu cầu hỗ trợ & bảo trì"),
            permission(PermissionCodes.BUILDING_READ, "Quản lý tòa", "Xem tòa nhà"),
            permission(PermissionCodes.BUILDING_MANAGE, "Quản lý tòa", "Thêm, sửa, xóa tòa nhà"),
            permission(PermissionCodes.FLOOR_READ, "Quản lý tầng", "Xem tầng"),
            permission(PermissionCodes.FLOOR_MANAGE, "Quản lý tầng", "Thêm, sửa, xóa tầng"),
            permission(PermissionCodes.ROOM_READ, "Quản lý phòng", "Xem phòng"),
            permission(PermissionCodes.ROOM_MANAGE, "Quản lý phòng", "Thêm, sửa, xóa và nhập phòng"),
            permission(PermissionCodes.ASSET_READ, "Tài sản phòng", "Xem tài sản"),
            permission(PermissionCodes.ASSET_MANAGE, "Tài sản phòng", "Quản lý tài sản và lịch sử bảo trì"),
            permission(PermissionCodes.UTILITY_INFO_READ, "Thông tin điện nước", "Xem thông tin điện nước các phòng"),
            permission(PermissionCodes.IOT_READ, "Thiết bị IoT", "Xem thiết bị IoT"),
            permission(PermissionCodes.IOT_MANAGE, "Thiết bị IoT", "Thêm, sửa, xóa thiết bị IoT"),
            permission(PermissionCodes.AI_READ, "Cảnh báo AI", "Xem cảnh báo AI"),
            permission(PermissionCodes.AI_ALERT_PROCESS, "Cảnh báo AI", "Tiếp nhận và xử lý cảnh báo"),
            permission(PermissionCodes.BILL_READ, "Thanh toán", "Xem khoản thu, giao dịch và hóa đơn"),
            permission(PermissionCodes.BILL_MANAGE, "Thanh toán", "Quản lý thanh toán và đối soát"),
            permission(PermissionCodes.ROOM_UTILITY_BILL_READ, "Hóa đơn điện nước phòng", "Xem hóa đơn điện nước phòng"),
            permission(PermissionCodes.ROOM_UTILITY_BILL_MANAGE, "Hóa đơn điện nước phòng", "Chốt, thu tiền và xét báo cáo"),
            permission(PermissionCodes.REFUND_LOG_READ, "Nhật ký hoàn tiền", "Xem nhật ký hoàn tiền"),
            permission(PermissionCodes.STUDENT_READ, "Sinh viên", "Xem thông tin sinh viên"),
            permission(PermissionCodes.STUDENT_UPDATE, "Sinh viên", "Cập nhật thông tin sinh viên"),
            permission(PermissionCodes.STUDENT_EXPORT, "Sinh viên", "Xuất danh sách sinh viên"),
            permission(PermissionCodes.NOTIFICATION_READ, "Hộp thông báo", "Xem hộp thông báo"),
            permission(PermissionCodes.NOTIFICATION_MANAGE, "Quản lý thông báo", "Quản lý thông báo đã gửi"),
            permission(PermissionCodes.NOTIFICATION_SEND, "Gửi thông báo", "Soạn và gửi thông báo"),
            permission(PermissionCodes.REPORT_ROOM_READ, "Báo cáo phòng", "Xem báo cáo phòng"),
            permission(PermissionCodes.REPORT_ROOM_EXPORT, "Báo cáo phòng", "Xuất báo cáo phòng"),
            permission(PermissionCodes.REPORT_OCCUPANCY_READ, "Báo cáo công suất phòng", "Xem báo cáo công suất phòng"),
            permission(PermissionCodes.REPORT_OCCUPANCY_EXPORT, "Báo cáo công suất phòng", "Xuất báo cáo công suất phòng"),
            permission(PermissionCodes.REPORT_UTILITY_READ, "Báo cáo điện nước", "Xem báo cáo điện nước"),
            permission(PermissionCodes.REPORT_UTILITY_EXPORT, "Báo cáo điện nước", "Xuất báo cáo điện nước"),
            permission(PermissionCodes.REPORT_DEBT_READ, "Báo cáo công nợ", "Xem báo cáo công nợ"),
            permission(PermissionCodes.REPORT_DEBT_EXPORT, "Báo cáo công nợ", "Xuất báo cáo công nợ"),
            permission(PermissionCodes.REPORT_REVENUE_READ, "Báo cáo doanh thu", "Xem báo cáo doanh thu"),
            permission(PermissionCodes.REPORT_REVENUE_EXPORT, "Báo cáo doanh thu", "Xuất báo cáo doanh thu"),
            permission(PermissionCodes.REGISTRATION_CAMPAIGN_READ, "Đợt đăng ký", "Xem đợt đăng ký"),
            permission(PermissionCodes.REGISTRATION_CAMPAIGN_MANAGE, "Đợt đăng ký", "Tạo, sửa, đóng đợt đăng ký"),
            permission(PermissionCodes.UTILITY_TARIFF_READ, "Cấu hình giá điện nước", "Xem giá và lịch chốt điện nước"),
            permission(PermissionCodes.UTILITY_TARIFF_MANAGE, "Cấu hình giá điện nước", "Sửa giá và lịch chốt điện nước"),
            permission(PermissionCodes.REGULATION_READ, "Quy định KTX", "Xem quy định"),
            permission(PermissionCodes.REGULATION_MANAGE, "Quy định KTX", "Quản lý quy định"),
            permission(PermissionCodes.AI_CONFIGURE, "Cấu hình Chat AI", "Cấu hình Chat AI"),
            permission(PermissionCodes.ANOMALY_MODEL_READ, "Model AI", "Xem model AI"),
            permission(PermissionCodes.ANOMALY_MODEL_RETRAIN, "Model AI", "Huấn luyện lại model AI"),
            permission(PermissionCodes.ACCESS_CONTROL_MANAGE, "Phân quyền", "Quản lý người dùng và phân quyền"),
            permission(PermissionCodes.AUDIT_LOG_READ, "Nhật ký hệ thống", "Xem nhật ký hệ thống"),
            permission(PermissionCodes.CHAT_USE, "Cổng sinh viên", "Sinh viên nhắn ban quản lý"));

    public static final Set<String> ALL_CODES = ALL.stream()
            .map(Definition::code)
            .collect(Collectors.toUnmodifiableSet());

    /** Safe operational baseline; sensitive configuration remains administrator-only. */
    public static final Set<String> DEFAULT_EMPLOYEE_CODES = Set.of(
            PermissionCodes.DASHBOARD_READ,
            PermissionCodes.STUDENT_READ,
            PermissionCodes.STUDENT_UPDATE,
            PermissionCodes.BUILDING_READ,
            PermissionCodes.FLOOR_READ,
            PermissionCodes.ROOM_READ,
            PermissionCodes.ASSET_READ,
            PermissionCodes.RESIDENCY_READ,
            PermissionCodes.REGISTRATION_READ,
            PermissionCodes.REGISTRATION_PROCESS,
            PermissionCodes.CHECK_IN_READ,
            PermissionCodes.CHECK_IN_PROCESS,
            PermissionCodes.ROOM_TRANSFER_READ,
            PermissionCodes.ROOM_TRANSFER_PROCESS,
            PermissionCodes.ROOM_CHECKOUT_READ,
            PermissionCodes.ROOM_CHECKOUT_PROCESS,
            PermissionCodes.MAINTENANCE_READ,
            PermissionCodes.MAINTENANCE_PROCESS,
            PermissionCodes.NOTIFICATION_READ,
            PermissionCodes.NOTIFICATION_SEND,
            PermissionCodes.NOTIFICATION_MANAGE,
            PermissionCodes.BILL_READ,
            PermissionCodes.REGULATION_READ,
            PermissionCodes.REPORT_ROOM_READ,
            PermissionCodes.REPORT_OCCUPANCY_READ,
            PermissionCodes.REPORT_UTILITY_READ,
            PermissionCodes.REPORT_DEBT_READ,
            PermissionCodes.REPORT_REVENUE_READ);

    /** Permissions that can be applied to endpoints in the student portal. */
    public static final Set<String> STUDENT_ASSIGNABLE_CODES = Set.of(
            PermissionCodes.CHAT_USE,
            PermissionCodes.DASHBOARD_READ,
            PermissionCodes.STUDENT_READ,
            PermissionCodes.STUDENT_UPDATE,
            PermissionCodes.ROOM_READ,
            PermissionCodes.RESIDENCY_READ,
            PermissionCodes.REGISTRATION_READ,
            PermissionCodes.CHECK_IN_READ,
            PermissionCodes.ROOM_TRANSFER_READ,
            PermissionCodes.ROOM_CHECKOUT_READ,
            PermissionCodes.MAINTENANCE_READ,
            PermissionCodes.NOTIFICATION_READ,
            PermissionCodes.BILL_READ,
            PermissionCodes.REGULATION_READ);

    public static final Set<String> EMPLOYEE_ASSIGNABLE_CODES = ALL.stream()
            .map(Definition::code)
            .filter(code -> !PermissionCodes.ACCESS_CONTROL_MANAGE.equals(code))
            // Student-only: messaging staff is meaningless for an employee account.
            .filter(code -> !PermissionCodes.CHAT_USE.equals(code))
            .collect(Collectors.toUnmodifiableSet());

    /** Các mã quyền được phép gán cho một vai trò. */
    public static Set<String> assignableCodes(UserRole role) {
        return switch (role) {
            case ADMIN -> ALL_CODES;
            case EMPLOYEE -> EMPLOYEE_ASSIGNABLE_CODES;
            case STUDENT -> STUDENT_ASSIGNABLE_CODES;
        };
    }

    /** Bộ cấu hình RBAC chứa quyền mặc định của vai trò; ADMIN có toàn quyền nên không có bộ riêng. */
    public static String configurationId(UserRole role) {
        return switch (role) {
            case ADMIN -> null;
            case EMPLOYEE -> "RBAC_V1";
            case STUDENT -> "RBAC_STUDENT_V1";
        };
    }

    /** Sắp các mã quyền theo thứ tự trong danh mục (bỏ mã không tồn tại). */
    public static Set<String> orderedCodes(Set<String> codes) {
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        ALL.forEach(permission -> {
            if (codes.contains(permission.code())) {
                ordered.add(permission.code());
            }
        });
        return ordered;
    }

    /** Quyền có mô tả trùng tên hiển thị. */
    private static Definition permission(String code, String group, String name) {
        return new Definition(code, group, name, name);
    }
}
