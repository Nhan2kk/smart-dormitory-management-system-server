package fit.se.smartdormitorymanagementsystemserver.service.search;

import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchGroup;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.PermissionService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Tìm kiếm nhanh toàn hệ thống: chạy lần lượt các nhóm người dùng có quyền xem (kiểm tra lại quyền
 * trong DB ở mỗi lần gọi), bỏ nhóm không có kết quả. Một nhóm lỗi không làm hỏng cả kết quả.
 */
@Service
public class GlobalSearchService {
    private static final Logger log = LoggerFactory.getLogger(GlobalSearchService.class);

    private final List<GlobalSearchProvider> providers;
    private final CurrentUserService currentUserService;
    private final PermissionService permissionService;

    /** Tạo service với mọi nhóm tìm kiếm đã đăng ký, sắp theo thứ tự hiển thị. */
    public GlobalSearchService(
            List<GlobalSearchProvider> providers,
            CurrentUserService currentUserService,
            PermissionService permissionService) {
        this.providers = providers.stream().sorted(Comparator.comparingInt(GlobalSearchProvider::order)).toList();
        this.currentUserService = currentUserService;
        this.permissionService = permissionService;
    }

    /** Tìm theo từ khóa trong các nhóm được phép. */
    public GlobalSearchResponse search(GlobalSearchRequest request) {
        String keyword = request.keyword().trim();
        int limit = request.limitOrDefault();
        User user = currentUserService.requireCurrentUser();
        Set<String> granted = permissionService.getEffectivePermissions(user);
        List<GlobalSearchGroup> groups = new ArrayList<>();
        for (GlobalSearchProvider provider : providers) {
            if (!canSee(user, granted, provider)) continue;
            try {
                GlobalSearchGroup group = provider.search(keyword, limit);
                if (!group.items().isEmpty()) groups.add(group);
            } catch (RuntimeException exception) {
                log.warn("Tìm kiếm nhanh: nhóm {} lỗi", provider.type(), exception);
            }
        }
        return new GlobalSearchResponse(keyword, groups);
    }

    private static boolean canSee(User user, Set<String> granted, GlobalSearchProvider provider) {
        return user.getRole() == UserRole.ADMIN || granted.contains(provider.permission());
    }
}
