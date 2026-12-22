package ma.talenthub.identity;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Lecture des utilisateurs de l'entreprise courante. */
public interface UserDirectory {

    Map<UUID, UserView> byIds(Collection<UUID> ids);

    List<UserView> activeUsers();
}
