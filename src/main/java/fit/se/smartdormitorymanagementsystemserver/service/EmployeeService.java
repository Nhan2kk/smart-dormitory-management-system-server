package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Created;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Detail;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Request;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Search;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Statistics;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Status;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.EmployeeStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Employee;
import fit.se.smartdormitorymanagementsystemserver.repository.EmployeeRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RefreshTokenRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hồ sơ nhân viên (chỉ ADMIN). Tái sử dụng phân quyền, BCrypt, refresh token và audit sẵn có. Luôn giữ ít nhất
 * một quản trị viên đang hoạt động; tài khoản bị khóa/xóa mềm bị thu hồi refresh token ngay.
 */
@Service
@Transactional
public class EmployeeService {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    /** Mật khẩu mặc định khi tạo hoặc đặt lại tài khoản nhân viên; nhân viên tự đổi sau khi đăng nhập. */
    public static final String DEFAULT_PASSWORD = "123456789";
    private static final String CODE_SEQUENCE = "employee_code_seq";
    private static final DateTimeFormatter CODE_PREFIX = DateTimeFormatter.ofPattern("yyMM", Locale.ROOT);

    private final EmployeeRepository employees;
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserService currentUser;
    private final PermissionService permissions;
    private final AccessControlService accessControl;
    private final AuditLogService audit;
    private final EntityManager entityManager;

    /** Tạo dịch vụ quản lý nhân viên. */
    public EmployeeService(
            EmployeeRepository employees,
            UserRepository users,
            RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder,
            CurrentUserService currentUser,
            PermissionService permissions,
            AccessControlService accessControl,
            AuditLogService audit,
            EntityManager entityManager) {
        this.employees = employees;
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.currentUser = currentUser;
        this.permissions = permissions;
        this.accessControl = accessControl;
        this.audit = audit;
        this.entityManager = entityManager;
    }

    // ---------------------------------------------------------------- Đọc

    /** Danh sách nhân viên phân trang, không lọc. */
    @Transactional(readOnly = true)
    public PageResponse<EmployeeResponse> getEmployees(int page, int size) {
        return search(new Search(page, size, null, null, null, null, null, null, null));
    }

    /** Tìm theo mã/tên/username, lọc trạng thái/vai trò/chức vụ/tòa phụ trách; không trả hồ sơ đã xóa mềm. */
    @Transactional(readOnly = true)
    public PageResponse<EmployeeResponse> search(Search request) {
        if (request.page() < 0 || request.size() < 1 || request.size() > 100) {
            throw badRequest("Phân trang không hợp lệ", "INVALID_PAGE");
        }
        var page = PageRequest.of(request.page(), request.size(), ListSort.resolve(
                request.sortBy(), request.sortDirection(), Map.of(
                        "code", "employeeCode", "name", "fullName", "role", "role", "status", "status"),
                Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.from(employees.findAll(filter(request), page).map(EmployeeResponse::from));
    }

    /** Chi tiết nhân viên kèm quyền hiệu lực. */
    @Transactional(readOnly = true)
    public Detail detail(String id) {
        Employee employee = find(id);
        return new Detail(EmployeeResponse.from(employee), permissions.getEffectivePermissions(employee));
    }

    /** Số nhân viên chưa xóa theo trạng thái. */
    @Transactional(readOnly = true)
    public Statistics statistics() {
        List<Object[]> rows = entityManager.createQuery(
                        "select e.status, count(e) from Employee e where e.deletedAt is null group by e.status",
                        Object[].class)
                .getResultList();
        long active = 0;
        long inactive = 0;
        for (Object[] row : rows) {
            long count = (Long) row[1];
            switch ((EmployeeStatus) row[0]) {
                case ACTIVE -> active = count;
                case INACTIVE -> inactive = count;
            }
        }
        return new Statistics(active + inactive, active, inactive);
    }

    // ---------------------------------------------------------------- Ghi

    /**
     * Tên đăng nhập chính là mã nhân viên: mã nhập vào nếu có, trống thì tự sinh; mật khẩu ban đầu là
     * {@link #DEFAULT_PASSWORD}.
     */
    public Created create(Request request) {
        validate(request, null);
        Employee employee = new Employee();
        String code = present(request.employeeCode()) ? request.employeeCode().trim() : nextEmployeeCode();
        employee.setEmployeeCode(code);
        employee.setUsername(code);
        UserRole role = parseRole(request.role());
        employee.setRole(role);
        apply(employee, request, role, true);
        employee.setPasswordHash(passwordEncoder.encode(DEFAULT_PASSWORD));
        employees.saveAndFlush(employee);
        audit(employee, "EMPLOYEE_CREATED", null);
        return new Created(EmployeeResponse.from(employee), DEFAULT_PASSWORD);
    }

    /** Cập nhật nhân viên; không cho làm mất quản trị viên cuối cùng; ghi nhật ký. */
    public EmployeeResponse update(String id, Request request) {
        users.lockActiveAdmins();
        Employee employee = locked(id);
        validate(request, id);
        UserRole role = parseRole(request.role());
        guardLastAdmin(employee, role, employee.isActive());
        boolean roleChanged = employee.getRole() != role;
        if (roleChanged) accessControl.updateUserRole(id, role);
        apply(employee, request, role, roleChanged);
        employees.saveAndFlush(employee);
        audit(employee, "EMPLOYEE_UPDATED", null);
        return EmployeeResponse.from(employee);
    }

    /** ACTIVE đăng nhập được; INACTIVE khóa tài khoản và thu hồi refresh token. */
    public EmployeeResponse status(Status request) {
        users.lockActiveAdmins();
        Employee employee = locked(request.id());
        EmployeeStatus status = parseStatus(request.status());
        boolean active = status != EmployeeStatus.INACTIVE;
        guardLastAdmin(employee, employee.getRole(), active);
        if (!active && currentUser.getCurrentUserId().equals(employee.getId())) {
            throw conflict("Không thể tự khóa tài khoản đang sử dụng", "CANNOT_DISABLE_SELF");
        }
        employee.setStatus(status);
        employee.setActive(active);
        refreshTokens.revokeAllByUserId(employee.getId());
        employees.save(employee);
        audit(employee, "EMPLOYEE_STATUS_CHANGED", request.reason());
        return EmployeeResponse.from(employee);
    }

    /** Đưa mật khẩu về mặc định, thu hồi phiên đăng nhập; ghi nhật ký. */
    public Created resetPassword(String id) {
        Employee employee = locked(id);
        String password = DEFAULT_PASSWORD;
        employee.setPasswordHash(passwordEncoder.encode(password));
        refreshTokens.revokeAllByUserId(id);
        employees.save(employee);
        audit(employee, "EMPLOYEE_PASSWORD_RESET", null);
        return new Created(EmployeeResponse.from(employee), password);
    }

    /** Xóa mềm: giữ hồ sơ cho lịch sử/audit, khóa đăng nhập và thu hồi refresh token. */
    public void delete(String id) {
        users.lockActiveAdmins();
        Employee employee = locked(id);
        if (currentUser.getCurrentUserId().equals(id)) {
            throw conflict("Không thể xóa tài khoản của chính mình", "CANNOT_DELETE_SELF");
        }
        guardLastAdmin(employee, employee.getRole(), false);
        employee.setDeletedAt(OffsetDateTime.now(ZoneOffset.UTC));
        employee.setActive(false);
        employee.setStatus(EmployeeStatus.INACTIVE);
        refreshTokens.revokeAllByUserId(id);
        employees.save(employee);
        audit(employee, "EMPLOYEE_DELETED", null);
    }

    /** Kiểm tra hồ sơ trước khi ghi; dùng lại cho chế độ chỉ kiểm tra của import nhân viên. */
    public void validate(Request request, String id) {
        parseRole(request.role());
        if (id == null && present(request.employeeCode())) {
            String code = request.employeeCode().trim();
            if (employees.findByEmployeeCodeIgnoreCase(code).isPresent() || users.existsByUsernameIgnoreCase(code)) {
                throw conflict("Mã nhân viên đã được sử dụng", "EMPLOYEE_CODE_EXISTS");
            }
        }
    }

    // ---------------------------------------------------------------- Hỗ trợ

    /** Điều kiện tìm nhân viên chưa xóa theo các bộ lọc. */
    private Specification<Employee> filter(Search request) {
        Specification<Employee> filter = (root, query, cb) -> cb.isNull(root.get("deletedAt"));
        if (present(request.keyword())) {
            String pattern = "%" + request.keyword().trim().toLowerCase(Locale.ROOT) + "%";
            filter = filter.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("fullName")), pattern),
                    cb.like(cb.lower(root.get("username")), pattern),
                    cb.like(cb.lower(root.get("employeeCode")), pattern)));
        }
        if (present(request.status())) {
            EmployeeStatus status = parseStatus(request.status());
            filter = filter.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (present(request.role())) {
            UserRole role = parseRole(request.role());
            filter = filter.and((root, query, cb) -> cb.equal(root.get("role"), role));
        }
        if (present(request.position())) {
            String pattern = "%" + request.position().toLowerCase(Locale.ROOT) + "%";
            filter = filter.and((root, query, cb) -> cb.like(cb.lower(root.get("position")), pattern));
        }
        if (present(request.buildingId())) {
            filter = filter.and((root, query, cb) -> {
                query.distinct(true);
                return cb.equal(root.join("buildings").get("id"), request.buildingId());
            });
        }
        return filter;
    }

    /**
     * Chỉ lưu họ tên và phòng ban. Chức vụ (cột bắt buộc) lấy theo vai trò khi tạo mới hoặc đổi vai trò; sửa hồ sơ
     * mà giữ vai trò thì giữ chức vụ đang có. Các thông tin hồ sơ khác không lưu.
     */
    private void apply(Employee employee, Request request, UserRole role, boolean resetPosition) {
        employee.setFullName(request.fullName().trim());
        if (resetPosition || !present(employee.getPosition())) {
            employee.setPosition(role == UserRole.ADMIN ? "Quản trị viên" : "Nhân viên");
        }
        if (request.department() != null) {
            employee.setDepartment(request.department().isBlank() ? null : request.department().trim());
        }
    }

    /**
     * Mã 8 chữ số: 4 số đầu là năm-tháng tạo (yyMM, giờ Việt Nam), 4 số sau tăng dần theo sequence PostgreSQL,
     * ví dụ 26110001. Bỏ qua mã hoặc tên đăng nhập đã có.
     */
    private String nextEmployeeCode() {
        String sql = entityManager.getEntityManagerFactory()
                .unwrap(SessionFactoryImplementor.class)
                .getJdbcServices()
                .getDialect()
                .getSequenceSupport()
                .getSequenceNextValString(CODE_SEQUENCE);
        String prefix = LocalDate.now(VN).format(CODE_PREFIX);
        String code;
        do {
            Number next = (Number) entityManager.createNativeQuery(sql).getSingleResult();
            code = prefix + String.format(Locale.ROOT, "%04d", next.longValue() % 10_000);
        } while (employees.existsByEmployeeCode(code) || users.existsByUsernameIgnoreCase(code));
        return code;
    }

    /** Chặn thay đổi làm hệ thống không còn quản trị viên nào đang hoạt động (danh sách admin đã bị khóa). */
    private void guardLastAdmin(Employee employee, UserRole nextRole, boolean nextActive) {
        boolean losesAdmin = employee.getRole() == UserRole.ADMIN
                && employee.isActive()
                && (nextRole != UserRole.ADMIN || !nextActive);
        if (losesAdmin && users.lockActiveAdmins().size() <= 1) {
            throw conflict("Phải còn ít nhất một quản trị viên đang hoạt động", "LAST_ADMIN");
        }
    }

    /** Nhân viên chưa xóa theo id; không thấy thì 404. */
    private Employee find(String id) {
        return employees.findById(id)
                .filter(employee -> employee.getDeletedAt() == null)
                .orElseThrow(EmployeeService::notFound);
    }

    /** Nhân viên theo id, khóa ghi; không thấy thì 404. */
    private Employee locked(String id) {
        return employees.findLocked(id).orElseThrow(EmployeeService::notFound);
    }

    /** Ghi nhật ký thao tác trên nhân viên. */
    private void audit(Employee employee, String action, String reason) {
        Map<String, Object> snapshot = Map.of(
                "employeeCode", employee.getEmployeeCode(),
                "status", employee.getStatus().name(),
                "role", employee.getRole().name());
        audit.recordSuccessAfterCommit(
                "EMPLOYEE", action, "Cập nhật hồ sơ nhân viên", "EMPLOYEE", employee.getId(), employee.getFullName(),
                null, snapshot, currentUser.getCurrentUser(), reason == null ? Map.of() : Map.of("reason", reason));
    }

    /** Vai trò nhân viên (chỉ EMPLOYEE hoặc ADMIN); sai thì 400. */
    private static UserRole parseRole(String value) {
        try {
            UserRole role = UserRole.valueOf(value.toUpperCase(Locale.ROOT));
            if (role != UserRole.STUDENT) return role;
        } catch (RuntimeException ignored) {
            // Rơi xuống lỗi chung bên dưới.
        }
        throw badRequest("Vai trò nhân viên không hợp lệ", "INVALID_ROLE");
    }

    /** Trạng thái làm việc từ chuỗi; sai thì 400. */
    private static EmployeeStatus parseStatus(String value) {
        try {
            return EmployeeStatus.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw badRequest("Trạng thái nhân viên không hợp lệ", "INVALID_STATUS");
        }
    }

    /** Chuỗi có nội dung. */
    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    /** Lỗi 404 không tìm thấy nhân viên. */
    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên", "EMPLOYEE_NOT_FOUND", null);
    }

    /** Lỗi 409 với mã lỗi. */
    private static ApiException conflict(String message, String code) {
        return new ApiException(HttpStatus.CONFLICT, message, code, null);
    }

    /** Lỗi 400 với mã lỗi. */
    private static ApiException badRequest(String message, String code) {
        return new ApiException(HttpStatus.BAD_REQUEST, message, code, null);
    }
}
