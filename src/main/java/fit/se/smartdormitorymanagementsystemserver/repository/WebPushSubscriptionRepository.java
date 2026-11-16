package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.notification.WebPushSubscription;
import java.util.Collection;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

/** Truy cập đăng ký nhận thông báo đẩy trên web (MongoDB). */
public interface WebPushSubscriptionRepository extends MongoRepository<WebPushSubscription, String> {
    /** Các đăng ký của những người dùng này. */
    List<WebPushSubscription> findByUserIdIn(Collection<String> userIds);

    /** Xóa đăng ký theo id nếu thuộc đúng người dùng. */
    long deleteByIdAndUserId(String id, String userId);
}
