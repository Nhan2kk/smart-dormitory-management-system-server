package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** BUG-005/007: sinh viên xem bản ghi của người khác nhận 404 như khi mã không tồn tại, không phải 403. */
class CurrentUserServiceOwnerTest {
    private final CurrentUserService service =
            new CurrentUserService(mock(UserRepository.class), mock(StudentRepository.class));

    private static User user(String id, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setRole(role);
        return user;
    }

    @Test
    void ownerCanView() {
        assertDoesNotThrow(() -> service.requireOwnerOrStaff(user("s1", UserRole.STUDENT), "s1", "x"));
    }

    @Test
    void otherStudentGetsNotFound() {
        ApiException ex = assertThrows(ApiException.class,
                () -> service.requireOwnerOrStaff(user("s2", UserRole.STUDENT), "s1", "Không tìm thấy yêu cầu"));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Không tìm thấy yêu cầu", ex.getMessage());
    }
}
