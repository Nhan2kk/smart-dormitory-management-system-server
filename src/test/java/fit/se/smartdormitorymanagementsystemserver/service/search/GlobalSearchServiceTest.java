package fit.se.smartdormitorymanagementsystemserver.service.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchGroup;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchItem;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.PermissionService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GlobalSearchServiceTest {
    private final CurrentUserService currentUser = mock(CurrentUserService.class);
    private final PermissionService permissions = mock(PermissionService.class);

    /** Nhóm giả: trả về một kết quả, hoặc ném lỗi nếu được yêu cầu. */
    private record FakeProvider(String type, String permission, int order, boolean fails, boolean empty)
            implements GlobalSearchProvider {
        @Override
        public GlobalSearchGroup search(String keyword, int limit) {
            if (fails) throw new IllegalStateException("boom");
            List<GlobalSearchItem> items = empty ? List.of() : List.of(new GlobalSearchItem("1", keyword, null, null, null));
            return new GlobalSearchGroup(type, items.size(), items);
        }
    }

    private GlobalSearchService service(User user, Set<String> granted, GlobalSearchProvider... providers) {
        when(currentUser.requireCurrentUser()).thenReturn(user);
        when(permissions.getEffectivePermissions(user)).thenReturn(granted);
        return new GlobalSearchService(List.of(providers), currentUser, permissions);
    }

    private static User user(UserRole role) {
        User user = new User();
        user.setRole(role);
        return user;
    }

    @Test
    void employeeOnlySeesGroupsTheyHavePermissionFor() {
        var result = service(user(UserRole.EMPLOYEE), Set.of("a.xem"),
                new FakeProvider("a", "a.xem", 1, false, false),
                new FakeProvider("b", "b.xem", 2, false, false))
                .search(new GlobalSearchRequest("A101", null));
        assertEquals(List.of("a"), result.groups().stream().map(GlobalSearchGroup::type).toList());
    }

    @Test
    void adminSeesEveryGroupInDisplayOrder() {
        var result = service(user(UserRole.ADMIN), Set.of(),
                new FakeProvider("late", "x", 9, false, false),
                new FakeProvider("early", "y", 1, false, false))
                .search(new GlobalSearchRequest("A101", 3));
        assertEquals(List.of("early", "late"), result.groups().stream().map(GlobalSearchGroup::type).toList());
    }

    @Test
    void failingOrEmptyGroupsAreSkipped() {
        var result = service(user(UserRole.ADMIN), Set.of(),
                new FakeProvider("broken", "x", 1, true, false),
                new FakeProvider("none", "y", 2, false, true),
                new FakeProvider("ok", "z", 3, false, false))
                .search(new GlobalSearchRequest("  A101  ", null));
        assertEquals(List.of("ok"), result.groups().stream().map(GlobalSearchGroup::type).toList());
        assertEquals("A101", result.keyword());
    }
}
