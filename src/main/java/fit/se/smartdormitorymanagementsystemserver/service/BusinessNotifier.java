package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Gửi thông báo nghiệp vụ sau khi giao dịch commit, chống gửi trùng theo mã sự kiện; lỗi gửi không làm hỏng nghiệp vụ.
 */
@Service
public class BusinessNotifier {
    private static final Logger log = LoggerFactory.getLogger(BusinessNotifier.class);
    private final NotifyService notifyService;
    private final UserRepository userRepository;

    /** Tạo bộ gửi thông báo nghiệp vụ. */
    public BusinessNotifier(NotifyService notifyService, UserRepository userRepository) {
        this.notifyService = notifyService;
        this.userRepository = userRepository;
    }

    /** Báo cho một sinh viên về thay đổi của yêu cầu. */
    public void student(String source, String requestId, String transition, String studentId,
            String title, String content, NotifyKind kind, NotificationPriority priority, String path) {
        afterCommit(source + ":" + requestId + ":" + transition, title, content, kind, priority, path,
                () -> userRepository.findById(studentId)
                        .filter(User::isActive).filter(user -> user.getDeletedAt() == null)
                        .map(List::of).orElseGet(List::of));
    }

    /** Báo cho mọi quản trị viên và nhân viên đang hoạt động. */
    public void staff(String source, String requestId, String transition,
            String title, String content, NotifyKind kind, NotificationPriority priority, String path) {
        afterCommit(source + ":" + requestId + ":" + transition, title, content, kind, priority, path,
                () -> userRepository.findByRoleInAndActiveTrue(List.of(UserRole.ADMIN, UserRole.EMPLOYEE))
                        .stream().filter(user -> user.getDeletedAt() == null).toList());
    }

    /** Báo cho mọi quản trị viên đang hoạt động. */
    public void admins(String source, String requestId, String transition,
            String title, String content, NotifyKind kind, NotificationPriority priority, String path) {
        afterCommit(source + ":" + requestId + ":" + transition, title, content, kind, priority, path,
                () -> userRepository.findByRoleInAndActiveTrue(List.of(UserRole.ADMIN))
                        .stream().filter(user -> user.getDeletedAt() == null).toList());
    }

    /** Báo cho danh sách người dùng cho trước. */
    public void users(String eventId, Collection<String> recipientIds, String title, String content,
            NotifyKind kind, NotificationPriority priority, String path) {
        List<String> ids = List.copyOf(recipientIds);
        afterCommit(eventId, title, content, kind, priority, path,
                () -> userRepository.findByIdInAndActiveTrue(ids).stream()
                        .filter(user -> user.getDeletedAt() == null).toList());
    }

    /** Báo cho một nhân viên theo tên đăng nhập. */
    public void staffMember(String source, String requestId, String transition, String username,
            String title, String content, String path) {
        afterCommit(source + ":" + requestId + ":" + transition, title, content,
                NotifyKind.WARNING, NotificationPriority.IMPORTANT, path,
                () -> userRepository.findByUsername(username)
                        .filter(User::isActive)
                        .filter(user -> user.getRole() == UserRole.ADMIN || user.getRole() == UserRole.EMPLOYEE)
                        .filter(user -> user.getDeletedAt() == null)
                        .map(List::of).orElseGet(List::of));
    }

    /** Gửi sau khi commit (gửi ngay nếu không có giao dịch); lỗi chỉ ghi log. */
    private void afterCommit(String eventId, String title, String content, NotifyKind kind,
            NotificationPriority priority, String path, Supplier<List<User>> recipients) {
        Runnable dispatch = () -> {
            try {
                notifyService.createSystemNotify(eventId, title, content, kind, priority, path, false,
                        recipients.get());
            } catch (Exception exception) {
                log.error("Cannot dispatch notification {} after commit", eventId, exception);
            }
        };
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatch.run();
                }
            });
        } else {
            dispatch.run();
        }
    }
}
