package ma.talenthub.sharing.domain;

import java.util.UUID;
import ma.talenthub.candidates.DocumentContent;

/** Ce qui passe du cabinet au client, et rien d'autre. */
record IncomingProfile(UUID shareId, UUID agencyId, String agencyName, String firstName, String lastName,
        String email, String phone, String city, String locale, String presentation, DocumentContent cv) {
}
