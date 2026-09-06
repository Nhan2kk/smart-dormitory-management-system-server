package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RegulationDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RegulationDocumentRepository
        extends JpaRepository<RegulationDocument, String>, JpaSpecificationExecutor<RegulationDocument> {
    long countByCategoryId(String categoryId);
}
