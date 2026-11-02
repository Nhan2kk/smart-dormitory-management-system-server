package fit.se.smartdormitorymanagementsystemserver.service.iotingest;

import fit.se.smartdormitorymanagementsystemserver.models.IotMessageReceipt;
import fit.se.smartdormitorymanagementsystemserver.repository.IotMessageReceiptRepository;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/** Chống xử lý trùng bản tin thiết bị theo {@code messageId} (MongoDB, tự hết hạn sau 7 ngày). */
@Service
public class IotMessageReceiptService {
    private static final Logger LOGGER = LoggerFactory.getLogger(IotMessageReceiptService.class);
    private static final int MAX_MESSAGE_ID_LENGTH = 64;

    private final IotMessageReceiptRepository repository;

    /** Tạo service biên nhận trên collection {@code iot_message_receipts}. */
    public IotMessageReceiptService(IotMessageReceiptRepository repository) {
        this.repository = repository;
    }

    /** {@code messageId} hợp lệ: 1–64 ký tự chữ, số, '-', '_', ':' hoặc '.'. */
    public boolean isValidMessageId(String messageId) {
        return messageId != null && !messageId.isBlank() && messageId.length() <= MAX_MESSAGE_ID_LENGTH
                && messageId.matches("[A-Za-z0-9_.:-]+");
    }

    /** Biên nhận của bản tin nếu đã được xử lý. */
    public Optional<IotMessageReceipt> find(String deviceId, String messageId) {
        return repository.findById(IotMessageReceipt.key(deviceId, messageId));
    }

    /** Chỉ gọi sau khi bản tin đã được lưu bền vững; ghi trùng do gửi đồng thời được bỏ qua. */
    public void record(String deviceId, String messageId, IotTelemetryKind kind, IotIngestionResult result) {
        IotMessageReceipt receipt = new IotMessageReceipt();
        receipt.setId(IotMessageReceipt.key(deviceId, messageId));
        receipt.setDeviceId(deviceId);
        receipt.setMessageId(messageId);
        receipt.setKind(kind.name());
        receipt.setHttpStatus(result.httpStatus());
        receipt.setResponseBody(result.body());
        receipt.setReceivedAt(Instant.now());
        try {
            repository.insert(receipt);
        } catch (DuplicateKeyException duplicate) {
            LOGGER.info("Biên nhận IoT {} đã được ghi bởi lần gửi đồng thời", receipt.getId());
        }
    }
}
