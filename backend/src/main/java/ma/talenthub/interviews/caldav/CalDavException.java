package ma.talenthub.interviews.caldav;

/** Échec d'un échange avec un serveur d'agenda, avec une raison compréhensible par l'utilisateur. */
public class CalDavException extends RuntimeException {

    public enum Reason {
        UNAUTHORIZED,
        NOT_FOUND,
        FORBIDDEN_ADDRESS,
        NOT_A_CALENDAR,
        CHANGED_MEANWHILE,
        UNREACHABLE,
        INVALID_RESPONSE
    }

    private final Reason reason;

    public CalDavException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public CalDavException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
