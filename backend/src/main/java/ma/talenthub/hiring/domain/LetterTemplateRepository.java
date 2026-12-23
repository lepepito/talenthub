package ma.talenthub.hiring.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface LetterTemplateRepository extends JpaRepository<LetterTemplate, UUID> {

    List<LetterTemplate> findAllByOrderByLocaleAscNameAsc();

    boolean existsByLocaleAndNameIgnoreCaseAndIdNot(String locale, String name, UUID id);
}
