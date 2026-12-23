package ma.talenthub.parsing.domain;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Reconnaissance optique par la commande {@code tesseract}.
 *
 * @param command   nom ou chemin de la commande
 * @param languages langues installées, au format de tesseract
 */
@ConfigurationProperties("talenthub.ocr")
public record OcrProperties(String command, String languages, Duration timeout) {
}
