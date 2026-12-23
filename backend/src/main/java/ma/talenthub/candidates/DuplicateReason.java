package ma.talenthub.candidates;

/** Pourquoi deux profils semblent désigner la même personne (§6). */
public enum DuplicateReason {
    SAME_PHONE,
    SAME_CV,
    SAME_NAME_AND_CITY
}
