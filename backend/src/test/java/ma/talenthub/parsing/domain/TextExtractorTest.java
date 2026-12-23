package ma.talenthub.parsing.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import ma.talenthub.parsing.CvAnalysisView.Method;
import ma.talenthub.shared.upload.DocumentType;
import ma.talenthub.support.Docx;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;

/** Nécessite tesseract (paquets tesseract-ocr, -fra et -eng) pour les images. */
class TextExtractorTest {

    private static final List<String> LINES = List.of("Sara IDRISSI", "Ingénieure logiciel",
            "sara.idrissi@exemple.ma", "Compétences", "Java, Spring Boot, PostgreSQL", "Langues",
            "Français courant, anglais B2");

    private final TextExtractor extractor =
            new TextExtractor(new Ocr(new OcrProperties("tesseract", "fra+eng", Duration.ofSeconds(60))));

    @Test
    void readsTheTextOfAPdf() throws Exception {
        var result = extractor.extract(DocumentType.PDF, pdf());

        assertThat(result.method()).isEqualTo(Method.TEXT);
        assertThat(result.text()).contains(LINES.get(0), LINES.get(1), LINES.get(4));
    }

    @Test
    void readsAWordDocumentIncludingTables() throws Exception {
        byte[] docx = Docx.of(List.of("Karim ALAOUI"), List.of(List.of("2021 - 2024", "Développeur chez Atos")));

        assertThat(DocumentType.detect(docx)).contains(DocumentType.DOCX);
        var result = extractor.extract(DocumentType.DOCX, docx);

        assertThat(result.method()).isEqualTo(Method.TEXT);
        assertThat(result.text()).contains("Karim ALAOUI", "2021 - 2024", "Développeur chez Atos");
    }

    @Test
    void readsAPhotographedCvByOcr() throws Exception {
        var result = extractor.extract(DocumentType.PNG, Ocr.png(render(pdf())));

        assertThat(result.method()).isEqualTo(Method.OCR);
        assertThat(result.text()).contains("Sara IDRISSI", "sara.idrissi@exemple.ma", "Spring Boot");
    }

    @Test
    void readsAScannedPdfByOcr() throws Exception {
        BufferedImage page = render(pdf());
        try (PDDocument scan = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage sheet = new PDPage(PDRectangle.A4);
            scan.addPage(sheet);
            try (PDPageContentStream content = new PDPageContentStream(scan, sheet)) {
                content.drawImage(LosslessFactory.createFromImage(scan, page), 0, 0, PDRectangle.A4.getWidth(),
                        PDRectangle.A4.getHeight());
            }
            scan.save(out);

            var result = extractor.extract(DocumentType.PDF, out.toByteArray());

            assertThat(result.method()).isEqualTo(Method.OCR);
            assertThat(result.text()).contains("Sara IDRISSI", "Spring Boot");
        }
    }

    private static byte[] pdf() throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 14);
                content.newLineAtOffset(60, 760);
                for (String line : LINES) {
                    content.showText(line);
                    content.newLineAtOffset(0, -24);
                }
                content.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    private static BufferedImage render(byte[] pdf) throws IOException {
        try (PDDocument document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            return new PDFRenderer(document).renderImageWithDPI(0, 200, ImageType.GRAY);
        }
    }
}
