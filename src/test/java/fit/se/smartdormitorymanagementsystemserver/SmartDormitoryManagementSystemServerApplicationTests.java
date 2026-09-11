package fit.se.smartdormitorymanagementsystemserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.security.JwtService;
import fit.se.smartdormitorymanagementsystemserver.service.StudentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SmartDormitoryManagementSystemServerApplicationTests {
    @Autowired
    private StudentService studentService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Test
    void contextLoads() {
    }

    @Test
    void studentSearchReturnsPagedData() {
        var response = studentService.getStudents(0, 7, null, null, null);

        assertEquals(0, response.page());
        assertEquals(7, response.size());
        assertEquals(7, response.content().size());
        assertTrue(response.totalElements() >= 10);
        assertTrue(response.totalPages() >= 2);
    }

    @Test
    void studentSearchRequestReturnsPagedJson() throws Exception {
        var admin = userRepository.findByUsername("admin").orElseThrow();
        String token = jwtService.generateAccessToken(admin);

        mockMvc.perform(post("/management/students/searchRequest")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "page": 0,
                                  "size": 7,
                                  "keyword": null,
                                  "status": null,
                                  "roomNumber": null
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(7))
                .andExpect(jsonPath("$.content.length()").value(7))
                .andExpect(jsonPath("$.totalElements").value(10));
    }

}
