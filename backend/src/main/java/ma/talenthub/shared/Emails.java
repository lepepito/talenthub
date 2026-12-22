package ma.talenthub.shared;

import java.util.Locale;

public final class Emails {

    private Emails() {
    }

    /** Forme comparable d'une adresse : sans espaces autour, en minuscules. */
    public static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
