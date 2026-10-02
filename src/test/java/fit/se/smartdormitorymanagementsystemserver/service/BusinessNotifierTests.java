package fit.se.smartdormitorymanagementsystemserver.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class BusinessNotifierTests {
    private final NotifyService notifyService = mock(NotifyService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final BusinessNotifier notifier = new BusinessNotifier(notifyService, userRepository);

    @AfterEach
    void cleanup() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void sendsOnlyAfterCommit() {
        User recipient = mock(User.class);
        when(recipient.isActive()).thenReturn(true);
        when(userRepository.findById("student-1")).thenReturn(Optional.of(recipient));
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();

        notifier.student("MAINTENANCE", "request-1", "REPAIRED", "student-1",
                "Đã sửa", "Xem kết quả", NotifyKind.SUCCESS, NotificationPriority.IMPORTANT, "/student/requests");
        verify(notifyService, never()).createSystemNotify(any(), any(), any(), any(), any(), any(),
                eq(false), any());

        TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
        verify(notifyService).createSystemNotify(eq("MAINTENANCE:request-1:REPAIRED"),
                eq("Đã sửa"), eq("Xem kết quả"), eq(NotifyKind.SUCCESS), eq(NotificationPriority.IMPORTANT),
                eq("/student/requests"), eq(false), any());
    }

    @Test
    void rollbackDoesNotDispatch() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        notifier.student("MAINTENANCE", "request-1", "REPAIRED", "student-1",
                "Đã sửa", "Xem kết quả", NotifyKind.SUCCESS, NotificationPriority.IMPORTANT, "/student/requests");
        TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCompletion(1));
        verify(notifyService, never()).createSystemNotify(any(), any(), any(), any(), any(), any(),
                eq(false), any());
    }
}
