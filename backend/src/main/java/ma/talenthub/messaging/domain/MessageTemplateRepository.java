package ma.talenthub.messaging.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface MessageTemplateRepository extends JpaRepository<MessageTemplate, UUID> {

    Optional<MessageTemplate> findByTemplateKeyAndLocale(String templateKey, String locale);

    boolean existsByTemplateKey(String templateKey);

    List<MessageTemplate> findAllByOrderByNameAscLocaleAsc();
}
