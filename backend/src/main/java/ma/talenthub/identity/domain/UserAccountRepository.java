package ma.talenthub.identity.domain;

import java.util.List;
import java.util.UUID;
import ma.talenthub.shared.security.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    List<UserAccount> findAllByOrderByFullNameAsc();

    List<UserAccount> findByActiveTrueOrderByFullNameAsc();

    long countByRoleAndActiveTrue(Role role);

    long countByActiveTrue();
}
