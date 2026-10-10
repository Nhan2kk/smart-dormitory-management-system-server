package fit.se.smartdormitorymanagementsystemserver.dto.payment;

/**
 * @param group      outstanding (còn nợ, gồm quá hạn) | overdue | dueSoon | paid | all
 * @param chargeType registration | maintenanceCost | checkoutSettlement | roomTransferSettlement
 */
public record StudentDebtSearchRequest(Integer page, Integer size, String group, String chargeType) {}
