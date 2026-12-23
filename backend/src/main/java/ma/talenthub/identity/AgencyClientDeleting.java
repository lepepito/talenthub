package ma.talenthub.identity;

import java.util.UUID;

/** Un client va être retiré du carnet : un module qui s'y réfère encore refuse en levant une erreur. */
public record AgencyClientDeleting(UUID clientId) {
}
