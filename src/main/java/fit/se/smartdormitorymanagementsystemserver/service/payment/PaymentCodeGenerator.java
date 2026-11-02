package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.repository.BillPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityPaymentAttemptRepository;
import java.security.SecureRandom;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Sinh mã thanh toán duy nhất (tiền tố + 8 ký tự dễ đọc) ghi vào nội dung chuyển khoản. */
@Component
public class PaymentCodeGenerator {
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private final SecureRandom random = new SecureRandom();
    private final SepayProperties properties;
    private final RegistrationPaymentAttemptRepository registrationAttempts;
    private final BillPaymentAttemptRepository billAttempts;

    /** Tạo bộ sinh mã dùng cấu hình SePay và kho lượt thanh toán để kiểm tra trùng. */
    public PaymentCodeGenerator(SepayProperties properties, RegistrationPaymentAttemptRepository registrationAttempts,
            BillPaymentAttemptRepository billAttempts) {
        this.properties = properties;
        this.registrationAttempts = registrationAttempts;
        this.billAttempts = billAttempts;
    }

    @Autowired
    private RoomUtilityPaymentAttemptRepository roomAttempts;

    /** Zero is excluded from legacy random codes, reserving a collision-free room-bill namespace. */
    public String nextRoomUtility() {
        for(int retry=0;retry<20;retry++) {
            StringBuilder code=new StringBuilder(properties.getPaymentCodePrefix()).append('0');
            for(int i=0;i<7;i++)code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            if(!roomAttempts.existsByPaymentCode(code.toString()))return code.toString();
        }
        throw new IllegalStateException("Cannot allocate room utility payment code");
    }

    /** Mã thanh toán mới chưa dùng (thử tối đa 20 lần). */
    public String next() {
        for (int retry = 0; retry < 20; retry++) {
            StringBuilder code = new StringBuilder(properties.getPaymentCodePrefix());
            for (int i = 0; i < 8; i++) code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            // Mã đăng ký KTX và mã hoá đơn dùng chung tiền tố nên phải duy nhất trên cả hai bảng.
            String value = code.toString();
            if (!registrationAttempts.existsByPaymentCode(value) && !billAttempts.existsByPaymentCode(value) && (roomAttempts == null || !roomAttempts.existsByPaymentCode(value))) return value;
        }
        throw new IllegalStateException("Cannot allocate a unique SePay payment code");
    }
}
