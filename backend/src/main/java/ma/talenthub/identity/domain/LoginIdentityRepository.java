package ma.talenthub.identity.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface LoginIdentityRepository extends JpaRepository<LoginIdentity, String> {
}
