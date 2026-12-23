package ma.talenthub.parsing;

import java.util.UUID;

/**
 * Un document vient d'être analysé, ou son profil corrigé à la main : les scores qui en dépendent sont
 * à recalculer.
 */
public record CvAnalyzed(UUID documentId, boolean corrected) {
}
