package ma.talenthub.parsing.domain;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import ma.talenthub.parsing.CvAnalysisView.Method;
import ma.talenthub.shared.upload.DocumentType;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.tika.exception.TikaException;
import org.apache.tika.exception.WriteLimitReachedException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.Parser;
import org.apache.tika.parser.microsoft.ooxml.OOXMLParser;
import org.apache.tika.parser.pdf.PDFParser;
import org.apache.tika.parser.pdf.PDFParserConfig;
import org.apache.tika.sax.BodyContentHandler;
import org.apache.tika.sax.WriteOutContentHandler;
import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

/** Texte d'un CV : celui du fichier quand il en contient, sinon celui lu dans l'image des pages. */
@Component
class TextExtractor {

    record Extracted(String text, Method method) {
    }

    static final int MAX_CHARACTERS = 100_000;
    private static final int MAX_PAGES = 6;
    /** En dessous, un PDF est considéré comme un scan sans texte. */
    private static final int MIN_LETTERS = 80;

    private final Ocr ocr;

    TextExtractor(Ocr ocr) {
        this.ocr = ocr;
    }

    Extracted extract(DocumentType type, byte[] content) throws Exception {
        return extract(type, content, MAX_PAGES);
    }

    /** @param pages nombre de pages lues d'un PDF ; l'aperçu du formulaire n'a besoin que de la première */
    Extracted extract(DocumentType type, byte[] content, int pages) throws Exception {
        return switch (type) {
            case PDF -> pdf(content, pages);
            case DOCX -> new Extracted(clean(tika(new OOXMLParser(), content, new ParseContext())), Method.TEXT);
            case PNG, JPEG -> new Extracted(clean(ocr.read(content)), Method.OCR);
        };
    }

    private Extracted pdf(byte[] content, int pages) throws Exception {
        PDFParserConfig config = new PDFParserConfig();
        // L'ordre du fichier garde les colonnes séparées, contrairement au tri par position.
        config.setSortByPosition(false);
        config.setMaxPages(pages);
        ParseContext context = new ParseContext();
        context.set(PDFParserConfig.class, config);
        String text = clean(tika(new PDFParser(), content, context));
        if (text.codePoints().filter(Character::isLetter).count() >= MIN_LETTERS) {
            return new Extracted(text, Method.TEXT);
        }
        return new Extracted(clean(String.join("\n", scan(content, pages))), Method.OCR);
    }

    private List<String> scan(byte[] content, int limit) throws IOException, InterruptedException {
        List<String> pages = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(content)) {
            PDFRenderer renderer = new PDFRenderer(document);
            for (int page = 0; page < Math.min(document.getNumberOfPages(), limit); page++) {
                var box = document.getPage(page).getCropBox();
                // 200 points par pouce, sans dépasser 3000 pixels de large (pages de taille anormale).
                float scale = Math.min(200f / 72, 3000f / Math.max(box.getWidth(), 1));
                pages.add(ocr.read(Ocr.png(renderer.renderImage(page, scale, ImageType.GRAY))));
            }
        }
        return pages;
    }

    private static String tika(Parser parser, byte[] content, ParseContext context)
            throws IOException, SAXException, TikaException {
        WriteOutContentHandler limited = new WriteOutContentHandler(MAX_CHARACTERS);
        try (TikaInputStream in = TikaInputStream.get(content)) {
            parser.parse(in, new BodyContentHandler(limited), new Metadata(), context);
        } catch (SAXException e) {
            // Limite de texte atteinte : on garde ce qui a été lu.
            if (!WriteLimitReachedException.isWriteLimitReached(e)) {
                throw e;
            }
        }
        return limited.toString();
    }

    /** Lignes sans espaces inutiles ni lignes vides répétées, caractères de contrôle retirés. */
    static String clean(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        int blank = 0;
        for (String line : raw.replace("\r", "").split("\n")) {
            String kept = line.replaceAll("[\\p{Cc}\\p{Cf}&&[^\t]]", "").replaceAll("[ \t\u00a0\u202f]+", " ").strip();
            if (kept.isEmpty()) {
                blank++;
                continue;
            }
            if (!out.isEmpty()) {
                out.append(blank > 0 ? "\n\n" : "\n");
            }
            blank = 0;
            out.append(kept);
            if (out.length() >= MAX_CHARACTERS) {
                break;
            }
        }
        return out.length() > MAX_CHARACTERS ? out.substring(0, MAX_CHARACTERS) : out.toString();
    }
}
