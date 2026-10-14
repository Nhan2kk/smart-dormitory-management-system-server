package fit.se.smartdormitorymanagementsystemserver.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import fit.se.smartdormitorymanagementsystemserver.dto.attachment.AttachmentResponse;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.service.AttachmentService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.excel.DynamicReportExcelWriter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** MVC contract tests: async lifecycle and attachment/Excel response serialization. */
class FileAsyncControllerTests {
    @Test void batchUploadReleasesRequestThreadAndReturnsOrderedAttachments() throws Exception {
        var service=mock(AttachmentService.class);
        when(service.uploadBatch(anyList())).thenReturn(List.of(new AttachmentResponse("1","a.jpg","3 B","image","url","image/jpeg")));
        var mvc=MockMvcBuilders.standaloneSetup(new AttachmentController(service)).build();
        var result=mvc.perform(multipart("/attachments/batch")
            .file(new MockMultipartFile("files","a.jpg","image/jpeg",new byte[]{1,2,3})))
            .andExpect(request().asyncStarted()).andReturn();
        mvc.perform(asyncDispatch(result)).andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("a.jpg"));
    }
    @Test void exportIsAsyncAndUsesAuthenticatedExporter() throws Exception {
        var users=mock(CurrentUserService.class);
        var user=new User(); user.setFullName("Nguyễn Văn An"); when(users.requireCurrentUser()).thenReturn(user);
        var mvc=MockMvcBuilders.standaloneSetup(new ReportExportController(new DynamicReportExcelWriter(),users)).build();
        var result=mvc.perform(post("/management/exports/excel").contentType("application/json").content(
            "{\"title\":\"Báo cáo\",\"columns\":[{\"key\":\"code\",\"label\":\"Mã\"}],\"rows\":[{\"code\":\"00123\"}]}"))
            .andExpect(request().asyncStarted()).andReturn();
        mvc.perform(asyncDispatch(result)).andExpect(status().isOk())
            .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .andExpect(header().string("Content-Disposition","attachment; filename=report.xlsx"));
    }
}
