package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatConversation;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.*;
import java.util.Set;
import org.junit.jupiter.api.*;
import org.springframework.http.HttpStatus;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChatAccessPolicyTest {
    CurrentUserService current=mock(CurrentUserService.class);
    PermissionService permissions=mock(PermissionService.class);
    ChatAccessPolicy policy=new ChatAccessPolicy(current,permissions);
    Employee employee;
    @BeforeEach void setup() {
        employee=new Employee(); employee.setId("staff"); employee.setRole(UserRole.EMPLOYEE);
        when(current.requireCurrentUser()).thenReturn(employee);
        when(permissions.getEffectivePermissions(employee)).thenReturn(Set.of());
    }
    @Test void employeeWithoutPermissionCannotViewOrReply() {
        assertEquals(HttpStatus.FORBIDDEN,assertThrows(ApiException.class,policy::view).getStatus());
        assertThrows(ApiException.class,policy::reply);
    }
    @Test void viewOnlyEmployeeCannotReply() {
        when(permissions.getEffectivePermissions(employee)).thenReturn(Set.of(PermissionCodes.CHAT_READ));
        assertSame(employee,policy.view()); assertThrows(ApiException.class,policy::reply);
    }
    @Test void revocationIsEffectiveImmediately() {
        when(permissions.getEffectivePermissions(employee)).thenReturn(Set.of(PermissionCodes.CHAT_READ,PermissionCodes.CHAT_REPLY),Set.of());
        assertTrue(policy.canView(employee)); assertFalse(policy.canView(employee));
    }
    @Test void inactiveEmployeeCannotReceiveRealtimeEvenWithPermission() {
        when(permissions.getEffectivePermissions(employee)).thenReturn(Set.of(PermissionCodes.CHAT_READ));
        employee.setStatus(EmployeeStatus.INACTIVE); assertFalse(policy.canView(employee));
        employee.setStatus(EmployeeStatus.ACTIVE); employee.setActive(false); assertFalse(policy.canView(employee));
    }
    @Test void administratorNeedsNoGrantedAuthorities() {
        User admin=new User(); admin.setRole(UserRole.ADMIN);
        when(current.requireCurrentUser()).thenReturn(admin);
        assertSame(admin,policy.view()); assertSame(admin,policy.reply()); assertSame(admin,policy.stats());
        verify(permissions,never()).getEffectivePermissions(admin);
    }
    @Test void administratorAccessDoesNotDependOnEmployeeRosterStatus() {
        employee.setRole(UserRole.ADMIN); employee.setStatus(EmployeeStatus.INACTIVE);
        assertTrue(policy.canView(employee)); assertTrue(policy.canReply(employee));
        employee.setActive(false); assertFalse(policy.canView(employee));
    }
    @Test void studentCannotCallManagementServicesEvenWithForgedAuthority() {
        User student=new User(); student.setId("student"); student.setRole(UserRole.STUDENT);
        when(current.requireCurrentUser()).thenReturn(student);
        when(permissions.getEffectivePermissions(student)).thenReturn(Set.of(PermissionCodes.CHAT_READ,PermissionCodes.CHAT_REPLY,PermissionCodes.CHAT_USE));
        assertThrows(ApiException.class,policy::view); assertThrows(ApiException.class,policy::reply);
        assertSame(student,policy.student());
    }
    @Test void otherStudentsConversationIsNotDisclosed() {
        ChatConversation c=new ChatConversation(); c.setStudentId("B"); employee.setId("A");
        assertEquals(HttpStatus.NOT_FOUND,assertThrows(ApiException.class,() -> policy.own(c,employee)).getStatus());
    }
}
