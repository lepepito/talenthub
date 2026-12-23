package ma.talenthub.parsing.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.YearMonth;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.shared.upload.Uploads;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Lecture immédiate d'un CV pour pré-remplir le formulaire de candidature (B1) : rien n'est
 * enregistré. C'est une aide : en cas de doute, d'erreur ou d'affluence, le candidat saisit
 * lui-même.
 */
@Service
public class CvPreviewService {

    private static final Logger log = LoggerFactory.getLogger(CvPreviewService.class);

    /** La reconnaissance d'une photo occupe un cœur plusieurs secondes : deux à la fois au plus. */
    private static final int CONCURRENT_READS = 2;
    private static final Duration WAIT = Duration.ofSeconds(3);

    private final Semaphore slots = new Semaphore(CONCURRENT_READS);
    private final TextExtractor extractor;
    private final CvParser parser;
    private final Clock clock;

    CvPreviewService(TextExtractor extractor, CvParser parser, Clock clock) {
        this.extractor = extractor;
        this.parser = parser;
        this.clock = clock;
    }

    public CvProfile read(Uploads.Upload cv) {
        try {
            if (!slots.tryAcquire(WAIT.toMillis(), TimeUnit.MILLISECONDS)) {
                return CvProfile.empty();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return CvProfile.empty();
        }
        try {
            String text = extractor.extract(cv.type(), cv.content(), 1).text();
            return parser.parse(text, YearMonth.now(clock));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return CvProfile.empty();
        } catch (Exception e) {
            // Sans le contenu : un CV ne doit pas se retrouver dans les journaux.
            log.warn("Aperçu d'un CV {} impossible : {}", cv.type(), e.getClass().getSimpleName());
            return CvProfile.empty();
        } finally {
            slots.release();
        }
    }
}
