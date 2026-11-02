package fit.se.smartdormitorymanagementsystemserver.dto.regulation;
/** Kết quả tải lên một tệp nội quy (văn bản đã tạo hoặc lỗi). */
public record RegulationBatchUploadResult(String filename, RegulationDocumentResponse document, String error) {}
