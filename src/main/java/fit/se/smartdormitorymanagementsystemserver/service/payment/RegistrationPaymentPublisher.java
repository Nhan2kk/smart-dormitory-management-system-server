package fit.se.smartdormitorymanagementsystemserver.service.payment;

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
        Runnable send = () -> {
            try {
                users.findById(studentId).ifPresent(user ->
                        messaging.convertAndSendToUser(user.getUsername(), "/queue/registration-payments", event));
            } catch (Exception error) { log.error("Cannot publish registration payment {}", event.registrationId(), error); }
        };
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { send.run(); }
            });
        } else send.run();
    }
}
