package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.enums.EmployeeStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Employee;
import fit.se.smartdormitorymanagementsystemserver.repository.EmployeeRepository;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Component
public class EmployeeLookupTool extends ManagementChatAiTool {
    private static final int LIMIT = 20;
    private static final List<Column> COLUMNS = List.of(
            new Column("employeeCode", "text"), new Column("fullName", "text"), new Column("position", "text"),
            new Column("status", "status"), new Column("buildings", "text"));

    private final EmployeeRepository employees;

    public EmployeeLookupTool(ChatAiDataShaper shaper, EmployeeRepository employees) {
        super(shaper);
        this.employees = employees;
    }

    @Override
    public String name() {
        return "tra_cuu_nhan_vien";
    }

    @Override
    public String description() {
        return "Chỉ ADMIN: tra cứu nhân viên theo từ khóa, trạng thái ACTIVE/ON_LEAVE/INACTIVE và tòa phụ trách. "
                + "Tổng và tổng theo trạng thái lấy trên toàn bộ dữ liệu khớp lọc, kèm tối đa 20 nhân viên. "
                + "Không trả thông tin liên hệ hoặc mật khẩu.";
    }

    @Override
    public Set<UserRole> allowedRoles() {
        return Set.of(UserRole.ADMIN);
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of();
    }

    @Override
    public String dataSourceId() {
        return ChatAiDataSources.STAFF_DATA;
    }

    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(
                ChatAiToolParameter.text("tu_khoa", "Họ tên hoặc mã nhân viên", 100, false),
                ChatAiToolParameter.oneOf(
                        "trang_thai", "Trạng thái nhân viên", List.of("ACTIVE", "ON_LEAVE", "INACTIVE")),
                ChatAiToolParameter.text("toa", "Tên tòa phụ trách", 100, false));
    }

    @Override
    public List<String> suggestionKeys() {
        return List.of("chatDatabase.questions." + name());
    }

    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        Specification<Employee> filter = filter(arguments);
        Page<Employee> page = employees.findAll(filter, PageRequest.of(0, LIMIT, Sort.by("employeeCode")));

        ArrayNode items = shaper.array();
        page.getContent().forEach(employee -> items.add(shaper.tree(row(employee))));
        // Đếm theo trạng thái trên toàn bộ kết quả khớp lọc, không phải trên trang đã cắt.
        ArrayNode groups = shaper.array();
        for (EmployeeStatus status : EmployeeStatus.values()) {
            Specification<Employee> byStatus = filter.and((root, query, cb) -> cb.equal(root.get("status"), status));
            groups.add(shaper.tree(Map.of("group", status.name(), "value", employees.count(byStatus))));
        }

        ObjectNode data = shaper.object();
        data.put("total", page.getTotalElements());
        data.put("rowsListed", items.size());
        data.set("groups", groups);
        data.set("items", items);
        return ChatAiToolOutput.of(data, shaper.table(
                "chatDatabase.titles.employees", SCOPE, COLUMNS, items, page.getTotalElements()));
    }

    private static Specification<Employee> filter(ChatAiToolArguments arguments) {
        Specification<Employee> filter = (root, query, cb) -> cb.isNull(root.get("deletedAt"));
        String keyword = arguments.text("tu_khoa");
        if (keyword != null) {
            String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
            filter = filter.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("fullName")), pattern),
                    cb.like(cb.lower(root.get("employeeCode")), pattern)));
        }
        String status = arguments.text("trang_thai");
        if (status != null) {
            EmployeeStatus value = EmployeeStatus.valueOf(status);
            filter = filter.and((root, query, cb) -> cb.equal(root.get("status"), value));
        }
        String building = arguments.text("toa");
        if (building != null) {
            String pattern = "%" + building.toLowerCase(Locale.ROOT) + "%";
            filter = filter.and((root, query, cb) -> {
                query.distinct(true);
                return cb.like(cb.lower(root.join("buildings").get("name")), pattern);
            });
        }
        return filter;
    }

    private static Map<String, Object> row(Employee employee) {
        String buildings = employee.getBuildings().stream()
                .map(Building::getName)
                .sorted()
                .collect(Collectors.joining(", "));
        return Map.of(
                "employeeCode", employee.getEmployeeCode(),
                "fullName", employee.getFullName(),
                "position", employee.getPosition(),
                "status", employee.getStatus().name(),
                "buildings", buildings);
    }
}
