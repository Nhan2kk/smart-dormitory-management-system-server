package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.repository.BillPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationPaymentAttemptRepository;
import java.security.SecureRandom;
import org.springframework.stereotype.Component;

@Component
public class PaymentCodeGenerator {
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private final SecureRandom random = new SecureRandom();
    private final SepayProperties properties;
    private final RegistrationPaymentAttemptRepository registrationAttempts;
    private final BillPaymentAttemptRepository billAttempts;

    public PaymentCodeGenerator(SepayProperties properties, RegistrationPaymentAttemptRepository registrationAttempts,
            BillPaymentAttemptRepository billAttempts) {
        this.properties = properties;
        this.registrationAttempts = registrationAttempts;
        this.billAttempts = billAttempts;
    }

    public String next() {
        for (int retry = 0; retry < 20; retry++) {
            StringBuilder code = new StringBuilder(properties.getPaymentCodePrefix());
            for (int i = 0; i < 8; i++) code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            // Mã đăng ký KTX và mã hoá đơn dùng chung tiền tố nên phải duy nhất trên cả hai bảng.
            String value = code.toString();
            if (!registrationAttempts.existsByPaymentCode(value) && !billAttempts.existsByPaymentCode(value)) return value;
        }
        throw new IllegalStateException("Cannot allocate a unique SePay payment code");
    }
}
