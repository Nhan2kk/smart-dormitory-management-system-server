package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatConversation;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Rechecks the database permissions on every operation, including old JWTs. */
@Service
@RequiredArgsConstructor
public class ChatAccessPolicy {
    private final CurrentUserService current;
    private final PermissionService permissions;
    public boolean active(User u) {
        return u.isActive() && u.getDeletedAt()==null
                && (u.getRole()==UserRole.ADMIN || !(u instanceof Employee e) || e.getStatus()==EmployeeStatus.ACTIVE);
    }
    public boolean has(User u,String code) {
        return active(u) && (u.getRole()==UserRole.ADMIN || permissions.getEffectivePermissions(u).contains(code));
    }
    public boolean canView(User u) {
        return (u.getRole()==UserRole.ADMIN || u.getRole()==UserRole.EMPLOYEE) && has(u,PermissionCodes.CHAT_READ);
    }
    public boolean canReply(User u) { return canView(u) && has(u,PermissionCodes.CHAT_REPLY); }
    public User student() {
        User u=current.requireCurrentUser();
        if(u.getRole()!=UserRole.STUDENT || !has(u,PermissionCodes.CHAT_USE)) forbidden();
        return u;
    }
    public User view() { User u=current.requireCurrentUser(); if(!canView(u)) forbidden(); return u; }
    public User reply() { User u=current.requireCurrentUser(); if(!canReply(u)) forbidden(); return u; }
    public User admin() { User u=current.requireCurrentUser(); if(u.getRole()!=UserRole.ADMIN) forbidden(); return u; }
    public User stats() {
        User u=current.requireCurrentUser();
        if((u.getRole()!=UserRole.ADMIN && u.getRole()!=UserRole.EMPLOYEE) || !has(u,PermissionCodes.REPORT_READ)) forbidden();
        return u;
    }
    public void own(ChatConversation c, User u) {
        if(!c.getStudentId().equals(u.getId())) throw new ApiException(HttpStatus.NOT_FOUND,"Không tìm thấy cuộc trò chuyện");
    }
    public static void forbidden() { throw new ApiException(HttpStatus.FORBIDDEN,"Bạn không có quyền thực hiện thao tác này"); }
}
