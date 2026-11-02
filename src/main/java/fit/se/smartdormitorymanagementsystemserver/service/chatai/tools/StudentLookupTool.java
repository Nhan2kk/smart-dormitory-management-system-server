package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.StudentService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolException;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Công cụ chat AI: tra cứu sinh viên theo mã số sinh viên hoặc họ tên (tối đa 5 kết quả): lớp, khoa, phòng/giường, trạng thái lưu trú, trạng thái tài khoản và tình trạng tài chính KTX.
 */
@Component
public class StudentLookupTool extends ManagementChatAiTool {
    private static final int LIMIT = 5;
    /** Không gồm CCCD, ngày sinh, địa chỉ, tài khoản ngân hàng; SĐT/email bị che bớt. */
    private static final List<String> FIELDS = List.of(
            "studentCode", "fullName", "gender", "faculty", "className", "course", "building", "roomNumber",
            "bedNumber", "residencyStatus", "status", "dormFinancialStatus");
    private static final List<Column> COLUMNS = List.of(
            new Column("studentCode", "text"), new Column("fullName", "text"), new Column("className", "text"),
            new Column("roomNumber", "text"), new Column("residencyStatus", "status"),
            new Column("dormFinancialStatus", "status"));

    private final StudentService studentService;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public StudentLookupTool(ChatAiDataShaper shaper, StudentService studentService) {
        super(shaper);
        this.studentService = studentService;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "tra_cuu_sinh_vien";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Tra cứu sinh viên theo mã số sinh viên hoặc họ tên (tối đa 5 kết quả): lớp, khoa, phòng/giường, "
                + "trạng thái lưu trú, trạng thái tài khoản và tình trạng tài chính KTX. Số điện thoại và email "
                + "đã được che bớt.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.STUDENT_READ);
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.text("tu_khoa", "Mã số sinh viên hoặc họ tên cần tìm.", 50, true));
    }

    /**
     * Thực thi công cụ: tra cứu sinh viên theo mã số sinh viên hoặc họ tên (tối đa 5 kết quả): lớp, khoa, phòng/giường, trạng thái lưu trú, trạng thái tài khoản và tình trạng tài chính KTX.
     */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        String keyword = arguments.text("tu_khoa");
        if (keyword.length() < 2) throw new ChatAiToolException("Từ khóa tra cứu quá ngắn.");
        PageResponse<StudentResponse> page = studentService.getStudents(0, LIMIT, keyword, null, null);

        ArrayNode items = shaper.array();
        page.content().forEach(student -> {
            ObjectNode item = shaper.pick(student, FIELDS);
            String phone = ChatAiDataShaper.mask(student.phone());
            String email = ChatAiDataShaper.mask(student.email());
            if (phone != null) item.put("phoneMasked", phone);
            if (email != null) item.put("emailMasked", email);
            items.add(item);
        });
        ObjectNode data = shaper.object();
        data.put("totalMatches", page.totalElements());
        data.set("students", items);
        return ChatAiToolOutput.of(
                data,
                shaper.table("chatAssistant.data.titles.studentLookup", SCOPE, COLUMNS, items, page.totalElements()));
    }
}
