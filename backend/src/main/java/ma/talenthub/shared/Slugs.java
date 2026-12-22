package ma.talenthub.shared;

import java.text.Normalizer;
import java.util.Locale;

/** Transforme un titre en identifiant lisible dans une URL (« Développeur Java » → « developpeur-java »). */
public final class Slugs {

    private Slugs() {
    }

    public static String slugify(String text, String fallback) {
        String slug = Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (slug.length() > 60) {
            slug = slug.substring(0, 60).replaceAll("-$", "");
        }
        return slug.isEmpty() ? fallback : slug;
    }
}
