package fit.se.smartdormitorymanagementsystemserver.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService;
import fit.se.smartdormitorymanagementsystemserver.service.StudentService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Kiểm tra hợp đồng POST và phạm vi tài khoản của dashboard. MockMvc standalone chỉ kiểm tra
 * controller, không kiểm tra bộ lọc bảo mật, không khởi động Spring hoặc kết nối DB thật.
 */
class StudentDashboardReadControllerTests {
  @Test
  void profilePostUsesLoggedInUsernameRatherThanClientStudentId() throws Exception {
    var current = mock(CurrentUserService.class);
    var service = mock(StudentService.class);
    var student = new Student();
    student.setUsername("SV2026001");
    when(current.requireCurrentUser()).thenReturn(student);
    var mvc = MockMvcBuilders.standaloneSetup(new StudentProfileController(current, service)).build();

    mvc.perform(post("/student/profile").contentType("application/json")
        .content("{\"studentId\":\"someone-else\"}"))
        .andExpect(status().isOk());
    verify(service).getCurrentStudent("SV2026001");
    verifyNoMoreInteractions(service);
  }

  @Test
  void residencePostUsesLoggedInStudentRatherThanClientStudentId() throws Exception {
    var current = mock(CurrentUserService.class);
    var service = mock(ResidencyRecordService.class);
    var student = new Student();
    student.setId("logged-in-student");
    when(current.getCurrentStudent()).thenReturn(student);
    var mvc = MockMvcBuilders.standaloneSetup(new StudentResidencyRecordController(current, service)).build();

    mvc.perform(post("/student/residency-records").contentType("application/json")
        .content("{\"studentId\":\"someone-else\"}"))
        .andExpect(status().isOk());
    verify(service).getCurrentOrThrow("logged-in-student");
    verifyNoMoreInteractions(service);
  }
}
