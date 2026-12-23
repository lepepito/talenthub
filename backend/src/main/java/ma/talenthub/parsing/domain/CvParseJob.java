package ma.talenthub.parsing.domain;

import java.util.Optional;
import java.util.UUID;
import ma.talenthub.shared.jobs.JobHandler;
import org.apache.tika.exception.TikaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.xml.sax.SAXException;
import tools.jackson.databind.JsonNode;

/** Analyse un CV en tâche de fond. La lecture du fichier se fait sans connexion à la base. */
@Component
class CvParseJob implements JobHandler {

    private static final Logger log = LoggerFactory.getLogger(CvParseJob.class);
    private static final String UNREADABLE = "Ce fichier n'a pas pu être lu : saisissez les informations à la main";

    private final CvAnalysisService analyses;
    private final TextExtractor extractor;
    private final CvParser parser;
    private final TransactionTemplate transaction;

    CvParseJob(CvAnalysisService analyses, TextExtractor extractor, CvParser parser,
            PlatformTransactionManager transactionManager) {
        this.analyses = analyses;
        this.extractor = extractor;
        this.parser = parser;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public String type() {
        return CvAnalysisService.PARSE_JOB;
    }

    @Override
    public void handle(JsonNode payload) throws Exception {
        UUID documentId = UUID.fromString(payload.path("documentId").asString());
        Optional<CvAnalysisService.Source> source = transaction.execute(status -> analyses.pending(documentId));
        if (source.isEmpty()) {
            return;
        }
        long started = System.nanoTime();
        TextExtractor.Extracted extracted;
        try {
            extracted = extractor.extract(source.get().type(), source.get().content());
        } catch (TikaException | SAXException e) {
            // Fichier abîmé ou protégé : un nouvel essai donnerait le même résultat.
            log.info("CV {} illisible : {}", documentId, e.toString());
            transaction.executeWithoutResult(status -> analyses.abandon(documentId, UNREADABLE));
            return;
        }
        transaction.executeWithoutResult(status -> analyses.complete(documentId, extracted, parser));
        log.info("CV {} analysé ({}) en {} ms", documentId, extracted.method(), (System.nanoTime() - started) / 1_000_000);
    }

    @Override
    public int maxAttempts() {
        return 3;
    }

    @Override
    public void onFinalFailure(JsonNode payload, Exception error) {
        UUID documentId = UUID.fromString(payload.path("documentId").asString());
        transaction.executeWithoutResult(status -> analyses.abandon(documentId, UNREADABLE));
    }
}
