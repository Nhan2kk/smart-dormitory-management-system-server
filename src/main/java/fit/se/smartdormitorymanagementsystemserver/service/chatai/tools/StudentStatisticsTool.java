package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Stat;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentStatisticsResponse;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.StudentService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class StudentStatisticsTool extends ManagementChatAiTool {
    private final StudentService studentService;

    public StudentStatisticsTool(ChatAiDataShaper shaper, StudentService studentService) {
        super(shaper);
        this.studentService = studentService;
    }

    @Override
    public String name() {
        return "thong_ke_sinh_vien";
    }

    @Override
    public String description() {
        return "Thống kê sinh viên trong hệ thống: tổng số, số nam, số nữ và số sinh viên theo trạng thái "
                + "lưu trú (đang ở, chờ nhận phòng, chờ trả phòng...).";
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.STUDENT_READ);
    }

    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.studentStatistics");
    }

    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        StudentStatisticsResponse statistics = studentService.getStudentStatistics();
        List<Stat> stats = new ArrayList<>(List.of(
                new Stat("totalStudents", statistics.totalStudents(), "number"),
                new Stat("maleCount", statistics.maleCount(), "number"),
                new Stat("femaleCount", statistics.femaleCount(), "number")));
        statistics.residencyCounts().forEach((status, count) ->
                stats.add(new Stat("residency." + status, count, "number")));
        return ChatAiToolOutput.of(
                shaper.tree(statistics),
                ChatAiDataBlock.stats("chatAssistant.data.titles.studentStatistics", SCOPE, stats));
    }
}
