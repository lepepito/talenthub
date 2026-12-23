package ma.talenthub.parsing.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface CvAnalysisRepository extends JpaRepository<CvAnalysis, UUID> {

    Optional<CvAnalysis> findByDocumentId(UUID documentId);

    List<CvAnalysis> findByDocumentIdIn(Collection<UUID> documentIds);
}
