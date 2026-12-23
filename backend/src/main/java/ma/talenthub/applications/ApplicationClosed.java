package ma.talenthub.applications;

import java.util.UUID;

/** Candidature refusée ou retirée : ce qui était prévu pour elle (entretiens) doit être annulé. */
public record ApplicationClosed(UUID applicationId, ApplicationStatus status) {
}
