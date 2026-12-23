package ma.talenthub.hiring.domain;

import com.openhtmltopdf.bidi.support.ICUBidiReorderer;
import com.openhtmltopdf.bidi.support.ICUBidiSplitter;
import com.openhtmltopdf.extend.FSSupplier;
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.TextDirection;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * Met la lettre en page. Le texte suit une notation légère : paragraphes séparés par une ligne vide,
 * « # » et « ## » pour les titres, « - » pour les listes, « **gras** ». La police couvre le latin et
 * l'arabe, et l'arabe se compose de droite à gauche.
 */
@Component
class LetterPdf {

    /** Ce qui prouve la signature : repris sur la dernière page de la copie signée. */
    record Signature(String signerName, String email, String signedAt, String ip, String agent,
            String documentHash, String reference) {
    }

    private static final Pattern BOLD = Pattern.compile("\\*\\*(.+?)\\*\\*");

    private static final Map<String, List<String>> LABELS = Map.of(
            "fr", List.of("BROUILLON", "Certificat de signature électronique", "Signataire", "Adresse vérifiée",
                    "Signé le", "Adresse IP", "Navigateur", "Empreinte du document signé (SHA-256)", "Référence",
                    "Identité vérifiée par un code à usage unique envoyé à l'adresse du signataire."),
            "en", List.of("DRAFT", "Electronic signature certificate", "Signer", "Verified address", "Signed on",
                    "IP address", "Browser", "Fingerprint of the signed document (SHA-256)", "Reference",
                    "Identity checked with a single-use code sent to the signer's address."),
            "ar", List.of("مسودة", "شهادة التوقيع الإلكتروني", "الموقع", "العنوان المتحقق منه", "تاريخ التوقيع",
                    "عنوان IP", "المتصفح", "بصمة الوثيقة الموقعة (SHA-256)", "المرجع",
                    "تم التحقق من الهوية برمز للاستعمال مرة واحدة أرسل إلى عنوان الموقع."));

    byte[] letter(String content, String locale, String companyName, String brandColor, boolean draft) {
        String language = HiringNotifier.language(locale);
        var html = new StringBuilder();
        html.append("<div class=\"company\">").append(escape(companyName)).append("</div>");
        if (draft) {
            html.append("<div class=\"draft\">").append(LABELS.get(language).get(0)).append("</div>");
        }
        html.append(body(content));
        return pdf(language, brandColor, html, true);
    }

    /** Le document envoyé, tel quel, suivi d'une page qui décrit la signature. */
    byte[] signed(byte[] document, String locale, String companyName, String brandColor, Signature signature) {
        String language = HiringNotifier.language(locale);
        List<String> labels = LABELS.get(language);
        var html = new StringBuilder();
        html.append("<div class=\"company\">").append(escape(companyName)).append("</div>")
                .append("<h1>").append(labels.get(1)).append("</h1><p>").append(labels.get(9)).append("</p>");
        List<String> values = List.of(signature.signerName(), signature.email(), signature.signedAt(),
                signature.ip(), signature.agent(), signature.documentHash(), signature.reference());
        for (int i = 0; i < values.size(); i++) {
            html.append("<div class=\"label\">").append(labels.get(i + 2)).append("</div><div class=\"value\">")
                    .append(escape(values.get(i))).append("</div>");
        }
        var out = new ByteArrayOutputStream();
        try (PDDocument target = Loader.loadPDF(document);
                PDDocument certificate = Loader.loadPDF(pdf(language, brandColor, html, false))) {
            new PDFMergerUtility().appendDocument(target, certificate);
            target.save(out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    static String body(String content) {
        var html = new StringBuilder();
        for (String block : content.replace("\r\n", "\n").strip().split("\n\\s*\n")) {
            List<String> paragraph = new ArrayList<>();
            List<String> items = new ArrayList<>();
            for (String line : block.split("\n")) {
                String text = line.strip();
                if (text.startsWith("- ")) {
                    paragraph(html, paragraph);
                    items.add(inline(text.substring(2)));
                } else if (text.startsWith("# ") || text.startsWith("## ")) {
                    paragraph(html, paragraph);
                    list(html, items);
                    int level = text.startsWith("## ") ? 2 : 1;
                    html.append("<h").append(level).append('>').append(inline(text.substring(level + 1)))
                            .append("</h").append(level).append('>');
                } else if (!text.isEmpty()) {
                    list(html, items);
                    paragraph.add(inline(text));
                }
            }
            paragraph(html, paragraph);
            list(html, items);
        }
        return html.toString();
    }

    private static void paragraph(StringBuilder html, List<String> lines) {
        if (!lines.isEmpty()) {
            html.append("<p>").append(String.join("<br/>", lines)).append("</p>");
            lines.clear();
        }
    }

    private static void list(StringBuilder html, List<String> items) {
        if (!items.isEmpty()) {
            html.append("<div class=\"list\">");
            items.forEach(item -> html.append("<div class=\"item\">• ").append(item).append("</div>"));
            html.append("</div>");
            items.clear();
        }
    }

    private static String inline(String text) {
        return BOLD.matcher(escape(text)).replaceAll("<b>$1</b>");
    }

    /** Du XML : seuls les caractères réservés sont échappés, les accents restent tels quels. */
    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text == null ? "" : text, "UTF-8");
    }

    private static String style(String brandColor, boolean rtl, boolean numbered) {
        String start = rtl ? "right" : "left";
        String numbers = numbered ? " @bottom-center { content: counter(page) ' / ' counter(pages);"
                + " font-family: Plex; font-size: 8pt; color: #585e72; }" : "";
        return "@page { size: A4; margin: 20mm 20mm 22mm;" + numbers + " }"
                + "body { font-family: Plex; font-size: 10.5pt; line-height: 1.6; color: #171c33; text-align: "
                + start + "; margin: 0; }"
                + ".company { font-weight: bold; border-bottom: 3px solid " + brandColor
                + "; padding-bottom: 6px; margin-bottom: 20px; }"
                + ".draft { color: #b42318; font-weight: bold; margin-bottom: 12px; }"
                + "h1 { font-size: 16pt; line-height: 1.3; margin: 0 0 14px; }"
                + "h2 { font-size: 12pt; margin: 18px 0 6px; }"
                + "p { margin: 0 0 11px; }"
                + ".list { margin: 0 0 11px; }"
                + ".item { margin: 0 0 3px; padding-" + start + ": 10px; }"
                + ".label { color: #585e72; font-size: 9pt; margin-top: 10px; }"
                + ".value { word-wrap: break-word; }";
    }

    private static byte[] pdf(String language, String brandColor, CharSequence content, boolean numbered) {
        boolean rtl = language.equals("ar");
        String html = "<html lang=\"" + language + "\" dir=\"" + (rtl ? "rtl" : "ltr") + "\"><head><style>"
                + style(brandColor, rtl, numbered) + "</style></head><body>" + content + "</body></html>";
        var out = new ByteArrayOutputStream();
        var builder = new PdfRendererBuilder();
        builder.useFastMode();
        builder.useUnicodeBidiSplitter(new ICUBidiSplitter.ICUBidiSplitterFactory());
        builder.useUnicodeBidiReorderer(new ICUBidiReorderer());
        builder.defaultTextDirection(rtl ? TextDirection.RTL : TextDirection.LTR);
        builder.useFont(font("IBMPlexSansArabic-Regular.ttf"), "Plex", 400, FontStyle.NORMAL, true);
        builder.useFont(font("IBMPlexSansArabic-Bold.ttf"), "Plex", 700, FontStyle.NORMAL, true);
        builder.withHtmlContent(html, null);
        builder.toStream(out);
        try {
            builder.run();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private static FSSupplier<InputStream> font(String name) {
        return () -> {
            try {
                return new ClassPathResource("fonts/" + name).getInputStream();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        };
    }
}
