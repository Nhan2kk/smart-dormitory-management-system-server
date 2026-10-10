package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.BillPaymentEvent;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.RegistrationPaymentEvent;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class RegistrationPaymentPublisher {
    private static final Logger log = LoggerFactory.getLogger(RegistrationPaymentPublisher.class);
    private final SimpMessagingTemplate messaging;
    private final UserRepository users;
    public RegistrationPaymentPublisher(SimpMessagingTemplate messaging, UserRepository users) {
        this.messaging = messaging; this.users = users;
    }
    public void publish(String studentId, RegistrationPaymentEvent event) {
        sendAfterCommit(studentId, "/queue/registration-payments", event);
    }

    public void publishBill(String studentId, BillPaymentEvent event) {
        sendAfterCommit(studentId, "/queue/bill-payments", event);
    }

    private void sendAfterCommit(String studentId, String destination, Object event) {
        Runnable send = () -> {
            try {
                users.findById(studentId).ifPresent(user ->
                        messaging.convertAndSendToUser(user.getUsername(), destination, event));
            } catch (Exception error) { log.error("Cannot publish payment event to {}", destination, error); }
        };
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { send.run(); }
            });
        } else send.run();
    }
}
