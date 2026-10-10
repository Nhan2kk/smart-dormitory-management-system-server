package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationPaymentAttemptRepository;
import java.security.SecureRandom;
import org.springframework.stereotype.Component;

@Component
public class PaymentCodeGenerator {
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private final SecureRandom random = new SecureRandom();
    private final SepayProperties properties;
    private final RegistrationPaymentAttemptRepository repository;

    public PaymentCodeGenerator(SepayProperties properties, RegistrationPaymentAttemptRepository repository) {
        this.properties = properties;
        this.repository = repository;
    }

    public String next() {
        for (int retry = 0; retry < 20; retry++) {
            StringBuilder code = new StringBuilder(properties.getPaymentCodePrefix());
            for (int i = 0; i < 8; i++) code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            if (!repository.existsByPaymentCode(code.toString())) return code.toString();
        }
        throw new IllegalStateException("Cannot allocate a unique SePay payment code");
    }
}
