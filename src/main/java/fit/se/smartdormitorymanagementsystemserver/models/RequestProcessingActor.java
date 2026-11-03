package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;

/** Validates the actor when recording a staff action, without changing endpoint authorization. */
final class RequestProcessingActor {
    private RequestProcessingActor() {}

    static void requireStaff(User actor) {
        if (actor == null || actor.getId() == null || actor.getId().isBlank()
                || actor.getUsername() == null || actor.getUsername().isBlank()
                || (actor.getRole() != UserRole.ADMIN && actor.getRole() != UserRole.EMPLOYEE)) {
            throw new IllegalArgumentException("Người xử lý phải là tài khoản nhân viên hoặc quản trị viên có định danh");
        }
    }
}
