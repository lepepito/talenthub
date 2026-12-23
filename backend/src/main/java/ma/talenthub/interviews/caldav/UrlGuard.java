package ma.talenthub.interviews.caldav;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * L'adresse d'un agenda est saisie par un utilisateur et appelée par le serveur : sans contrôle, elle
 * permettrait d'atteindre le réseau interne (SSRF). Hors développement, seules les adresses publiques
 * en HTTPS sont acceptées.
 */
@Component
class UrlGuard {

    private final boolean allowPrivate;

    UrlGuard(CalendarProperties properties) {
        this.allowPrivate = properties.allowPrivateHosts();
    }

    URI parse(String address) {
        try {
            String text = address.strip();
            if (!text.contains("://")) {
                text = "https://" + text;
            }
            return check(new URI(text).normalize());
        } catch (URISyntaxException e) {
            throw forbidden("Adresse d'agenda incorrecte");
        }
    }

    URI check(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null) {
            throw forbidden("Adresse d'agenda incorrecte");
        }
        if (!scheme.equals("https") && !(allowPrivate && scheme.equals("http"))) {
            throw forbidden("L'adresse d'un agenda doit commencer par https://");
        }
        if (!allowPrivate) {
            try {
                for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
                    if (!isPublic(address)) {
                        throw forbidden("Cette adresse désigne un réseau privé : elle n'est pas autorisée");
                    }
                }
            } catch (UnknownHostException e) {
                throw new CalDavException(CalDavException.Reason.UNREACHABLE, "Serveur d'agenda introuvable", e);
            }
        }
        return uri;
    }

    static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet6Address) {
            return (bytes[0] & 0xfe) != 0xfc; // fc00::/7, adresses locales uniques
        }
        int first = bytes[0] & 0xff;
        int second = bytes[1] & 0xff;
        // 0.0.0.0/8 et 100.64.0.0/10 (réseaux d'opérateurs).
        return first != 0 && !(first == 100 && second >= 64 && second < 128);
    }

    private static CalDavException forbidden(String message) {
        return new CalDavException(CalDavException.Reason.FORBIDDEN_ADDRESS, message);
    }
}
