package ma.talenthub.identity.domain;

import java.nio.charset.StandardCharsets;
import ma.talenthub.shared.web.ApiException;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Règles sur les mots de passe. BCrypt ne prend en compte que 72 octets : au-delà, on refuse. */
final class Passwords {

    static final int MIN_LENGTH = 10;
    private static final int MAX_BYTES = 72;

    private Passwords() {
    }

    static void validate(String password) {
        if (password.length() < MIN_LENGTH) {
            throw ApiException.badRequest("auth.password_too_short", "Le mot de passe doit faire au moins 10 caractères");
        }
        if (tooLong(password)) {
            throw ApiException.badRequest("auth.password_too_long", "Le mot de passe est trop long");
        }
    }

    static boolean matches(PasswordEncoder encoder, String password, String hash) {
        return !tooLong(password) && encoder.matches(password, hash);
    }

    private static boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES;
    }
}
