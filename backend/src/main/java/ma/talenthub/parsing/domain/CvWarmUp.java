package ma.talenthub.parsing.domain;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import ma.talenthub.shared.upload.DocumentType;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * La première lecture d'un PDF indexe les polices du système et charge les analyseurs : plus de
 * quinze secondes. Elle est faite au démarrage (worker, et API pour le pré-remplissage), sur un
 * document vide de sens, pour que le premier vrai CV respecte le délai d'analyse (moins de 10 s).
 */
@Component
@Profile({"api", "worker"})
class CvWarmUp {

    private static final Logger log = LoggerFactory.getLogger(CvWarmUp.class);

    private final TextExtractor extractor;

    CvWarmUp(TextExtractor extractor) {
        this.extractor = extractor;
    }

    @EventListener(ApplicationReadyEvent.class)
    void warmUp() {
        Thread.ofPlatform().name("cv-warm-up").daemon().start(() -> {
            long started = System.nanoTime();
            try {
                extractor.extract(DocumentType.PDF, sample());
                log.info("Lecture des CV prête en {} ms", (System.nanoTime() - started) / 1_000_000);
            } catch (Exception e) {
                log.warn("Préparation de la lecture des CV impossible : {}", e.toString());
            }
        });
    }

    /** Un PDF d'une page avec du texte dans une police non embarquée, comme beaucoup de CV. */
    private static byte[] sample() throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                content.newLineAtOffset(50, 700);
                content.showText("Curriculum vitae : formation, expériences professionnelles, compétences et langues.");
                content.newLineAtOffset(0, -20);
                content.showText("Ce texte sert seulement à préparer la lecture des fichiers reçus.");
                content.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}
