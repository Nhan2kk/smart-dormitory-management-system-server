package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.IotMessageReceipt;
import org.springframework.data.mongodb.repository.MongoRepository;

/** Biên nhận bản tin thiết bị (MongoDB) dùng để chống xử lý trùng. */
public interface IotMessageReceiptRepository extends MongoRepository<IotMessageReceipt, String> {}
