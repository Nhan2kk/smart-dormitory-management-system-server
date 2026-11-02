package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Stat;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.StudentService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Công cụ chat AI: hồ sơ của chính sinh viên đang hỏi: họ tên, mã số sinh viên, khoa, lớp, khóa, tòa/phòng/giường đang ở, trạng thái lưu trú và tình trạng tài chính KTX.
 */
@Component
public class StudentProfileTool extends StudentChatAiTool {
    /** Không gồm CCCD, số điện thoại, email, địa chỉ, tài khoản ngân hàng. */
    private static final List<String> FIELDS = List.of(
            "studentCode", "fullName", "gender", "faculty", "className", "major", "course",
            "building", "floor", "roomNumber", "bedNumber", "residencyStatus", "startDate", "endDate",
            "status", "dormFinancialStatus");

    private final CurrentUserService currentUserService;
    private final StudentService studentService;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public StudentProfileTool(
            ChatAiDataShaper shaper, CurrentUserService currentUserService, StudentService studentService) {
        super(shaper);
        this.currentUserService = currentUserService;
        this.studentService = studentService;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "xem_ho_so_ca_nhan";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Hồ sơ của chính sinh viên đang hỏi: họ tên, mã số sinh viên, khoa, lớp, khóa, "
                + "tòa/phòng/giường đang ở, trạng thái lưu trú và tình trạng tài chính KTX.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.STUDENT_READ);
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.myRoom");
    }

    /**
     * Thực thi công cụ: hồ sơ của chính sinh viên đang hỏi: họ tên, mã số sinh viên, khoa, lớp, khóa, tòa/phòng/giường đang ở, trạng thái lưu trú và tình trạng tài chính KTX.
     */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        StudentResponse student =
                studentService.getCurrentStudent(currentUserService.requireCurrentUser().getUsername());
        String room = Stream.of(student.building(), student.roomNumber(), student.bedNumber())
                .filter(Objects::nonNull)
                .filter(value -> !value.isBlank())
                .collect(Collectors.joining(" · "));
        return ChatAiToolOutput.of(
                shaper.pick(student, FIELDS),
                ChatAiDataBlock.stats("chatAssistant.data.titles.profile", SCOPE, List.of(
                        new Stat("studentCode", student.studentCode(), "text"),
                        new Stat("fullName", student.fullName(), "text"),
                        new Stat("faculty", student.faculty(), "text"),
                        new Stat("className", student.className(), "text"),
                        new Stat("room", room.isBlank() ? null : room, "text"),
                        new Stat("residencyStatus", student.residencyStatus(), "status"))));
    }
}
