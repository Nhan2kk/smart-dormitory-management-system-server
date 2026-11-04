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

    public static final List<Definition> ALL = List.of(
            permission(PermissionCodes.CHAT_USE, "Tin nhắn hỗ trợ", "Sinh viên nhắn ban quản lý"),
            permission(PermissionCodes.CHAT_READ, "Tin nhắn hỗ trợ", "Xem hộp thư hỗ trợ"),
            permission(PermissionCodes.CHAT_REPLY, "Tin nhắn hỗ trợ", "Trả lời và xử lý cuộc trò chuyện"),
            permission(PermissionCodes.DASHBOARD_READ, "Tổng quan", "Xem bảng điều khiển"),
            permission(PermissionCodes.STUDENT_READ, "Sinh viên", "Xem thông tin sinh viên"),
            permission(PermissionCodes.STUDENT_UPDATE, "Sinh viên", "Cập nhật thông tin sinh viên"),
            permission(PermissionCodes.STUDENT_EXPORT, "Sinh viên", "Xuất danh sách sinh viên"),
            permission(PermissionCodes.FACILITY_READ, "Cơ sở vật chất", "Xem tòa nhà, tầng và phòng"),
            permission(PermissionCodes.FACILITY_MANAGE, "Cơ sở vật chất", "Quản lý tòa nhà, tầng và phòng"),
            permission(PermissionCodes.ASSET_READ, "Tài sản", "Xem tài sản"),
            permission(PermissionCodes.ASSET_MANAGE, "Tài sản", "Quản lý tài sản và lịch sử bảo trì"),
            permission(PermissionCodes.RESIDENCY_READ, "Hồ sơ cư trú", "Xem hồ sơ cư trú"),
            permission(PermissionCodes.REGISTRATION_READ, "Đăng ký", "Xem đơn đăng ký"),
            permission(PermissionCodes.REGISTRATION_PROCESS, "Đăng ký", "Xử lý đơn đăng ký"),
            permission(PermissionCodes.REGISTRATION_CAMPAIGN_MANAGE, "Đăng ký", "Quản lý đợt đăng ký"),
            permission(PermissionCodes.CHECK_IN_READ, "Nhận phòng", "Xem thông tin nhận phòng"),
            permission(PermissionCodes.CHECK_IN_PROCESS, "Nhận phòng", "Xử lý nhận phòng"),
            permission(PermissionCodes.ROOM_TRANSFER_READ, "Yêu cầu", "Xem yêu cầu chuyển phòng"),
            permission(PermissionCodes.ROOM_TRANSFER_PROCESS, "Yêu cầu", "Xử lý yêu cầu chuyển phòng"),
            permission(PermissionCodes.ROOM_CHECKOUT_READ, "Yêu cầu", "Xem yêu cầu trả phòng"),
            permission(PermissionCodes.ROOM_CHECKOUT_PROCESS, "Yêu cầu", "Xử lý yêu cầu trả phòng"),
            permission(PermissionCodes.MAINTENANCE_READ, "Yêu cầu", "Xem yêu cầu bảo trì"),
            permission(PermissionCodes.MAINTENANCE_PROCESS, "Yêu cầu", "Xử lý yêu cầu bảo trì"),
            permission(PermissionCodes.NOTIFICATION_READ, "Thông báo", "Xem thông báo"),
            permission(PermissionCodes.NOTIFICATION_SEND, "Thông báo", "Gửi thông báo"),
            permission(PermissionCodes.NOTIFICATION_MANAGE, "Thông báo", "Quản lý thông báo"),
            permission(PermissionCodes.BILL_READ, "Hóa đơn", "Xem hóa đơn"),
            permission(PermissionCodes.BILL_MANAGE, "Hóa đơn", "Quản lý hóa đơn và thanh toán"),
            permission(PermissionCodes.REGULATION_READ, "Nội quy", "Xem nội quy"),
            permission(PermissionCodes.REGULATION_MANAGE, "Nội quy", "Quản lý nội quy"),
            permission(PermissionCodes.REPORT_READ, "Báo cáo", "Xem báo cáo"),
            permission(PermissionCodes.REPORT_EXPORT, "Báo cáo", "Xuất báo cáo"),
            permission(PermissionCodes.IOT_READ, "IoT", "Xem thiết bị và dữ liệu IoT"),
            permission(PermissionCodes.IOT_MANAGE, "IoT", "Quản lý thiết bị IoT"),
            permission(PermissionCodes.UTILITY_TARIFF_READ, "Điện nước", "Xem cấu hình giá điện nước"),
            permission(PermissionCodes.UTILITY_TARIFF_MANAGE, "Điện nước", "Quản lý cấu hình giá điện nước"),
            permission(PermissionCodes.AI_READ, "AI", "Xem cảnh báo AI"),
            permission(PermissionCodes.AI_CONFIGURE, "AI", "Cấu hình hệ thống AI"),
            permission(PermissionCodes.ACCESS_CONTROL_MANAGE, "Hệ thống", "Quản lý người dùng và phân quyền"),
            permission(PermissionCodes.AUDIT_LOG_READ, "Hệ thống", "Xem nhật ký hệ thống"));

    public static final Set<String> ALL_CODES = ALL.stream()
            .map(Definition::code)
            .collect(Collectors.toUnmodifiableSet());

    /** Safe operational baseline; sensitive configuration remains administrator-only. */
    public static final Set<String> DEFAULT_EMPLOYEE_CODES = Set.of(
            PermissionCodes.DASHBOARD_READ,
            PermissionCodes.STUDENT_READ,
            PermissionCodes.STUDENT_UPDATE,
            PermissionCodes.FACILITY_READ,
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
            PermissionCodes.REPORT_READ);

    /** Permissions that can be applied to endpoints in the student portal. */
    public static final Set<String> STUDENT_ASSIGNABLE_CODES = Set.of(
            PermissionCodes.CHAT_USE,
            PermissionCodes.DASHBOARD_READ,
            PermissionCodes.STUDENT_READ,
            PermissionCodes.STUDENT_UPDATE,
            PermissionCodes.FACILITY_READ,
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
