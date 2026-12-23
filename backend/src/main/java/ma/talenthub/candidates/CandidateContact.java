package ma.talenthub.candidates;

/** Coordonnées saisies à la candidature ou à l'ajout manuel. */
public record CandidateContact(String firstName, String lastName, String email, String phone, String city,
        String locale) {
}
