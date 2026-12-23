package ma.talenthub.pertinence;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import ma.talenthub.support.Docx;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Met en forme le texte d'un CV : PDF, document Word ou image « scannée ». */
final class CvRenderer {

    private CvRenderer() {
    }

    static byte[] render(CvCorpus.Person person) {
        try {
            return switch (person.format()) {
                case PDF -> pdf(person);
                case DOCX -> docx(person);
                case PNG -> png(person);
            };
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Les blocs d'une mise en page à deux colonnes qui vont dans la colonne étroite. */
    private static boolean aside(CvCorpus.Block block) {
        // Les rubriques courtes (compétences, langues, loisirs) : des lignes sans phrases longues.
        return block.title() != null && block.lines().stream().allMatch(line -> line.length() <= 40);
    }

    private static final class Page implements AutoCloseable {

        private final PDDocument document;
        private PDPageContentStream content;
        private float y;

        Page(PDDocument document) throws IOException {
            this.document = document;
            next();
        }

        private void next() throws IOException {
            if (content != null) {
                content.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            content = new PDPageContentStream(document, page);
            y = 800;
        }

        void line(String text, PDFont font, float size, float x, float width) throws IOException {
            for (String piece : wrap(text, font, size, width)) {
                if (y < 50) {
                    next();
                }
                content.beginText();
                content.setFont(font, size);
                content.newLineAtOffset(x, y);
                content.showText(piece);
                content.endText();
                y -= size * 1.45f;
            }
        }

        @Override
        public void close() throws IOException {
            content.close();
        }
    }

    private static List<String> wrap(String text, PDFont font, float size, float width) throws IOException {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && font.getStringWidth(candidate) / 1000 * size > width) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        lines.add(line.toString());
        return lines;
    }

    private static byte[] pdf(CvCorpus.Person person) throws IOException {
        PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        boolean columns = person.layout() == 3;
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            try (Page page = new Page(document)) {
                List<CvCorpus.Block> main = new ArrayList<>();
                List<CvCorpus.Block> side = new ArrayList<>();
                for (CvCorpus.Block block : person.cv()) {
                    (columns && aside(block) ? side : main).add(block);
                }
                if (columns) {
                    // En-tête sur toute la largeur, puis la colonne étroite, puis la colonne principale.
                    write(page, main.removeFirst(), regular, bold, 40, 515);
                    float top = page.y;
                    for (CvCorpus.Block block : side) {
                        write(page, block, regular, bold, 40, 160);
                    }
                    page.y = top;
                    for (CvCorpus.Block block : main) {
                        write(page, block, regular, bold, 220, 335);
                    }
                } else {
                    for (CvCorpus.Block block : main) {
                        write(page, block, regular, bold, 50, 495);
                    }
                }
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    private static void write(Page page, CvCorpus.Block block, PDFont regular, PDFont bold, float x, float width)
            throws IOException {
        if (block.title() == null) {
            page.line(block.lines().getFirst(), bold, 18, x, width);
            for (String line : block.lines().subList(1, block.lines().size())) {
                page.line(line, regular, 10.5f, x, width);
            }
        } else {
            page.y -= 8;
            page.line(block.title(), bold, 12.5f, x, width);
            for (String line : block.lines()) {
                page.line(line, regular, 10, x, width);
            }
        }
    }

    private static byte[] docx(CvCorpus.Person person) {
        List<CvCorpus.Block> blocks = new ArrayList<>(person.cv());
        if (person.layout() != 3) {
            return Docx.of(blocks.stream().flatMap(b -> text(b).stream()).toList(), List.of());
        }
        // Deux colonnes dans un tableau, comme les modèles de CV les plus répandus.
        List<String> header = text(blocks.removeFirst());
        String side = blocks.stream().filter(CvRenderer::aside).flatMap(b -> text(b).stream())
                .collect(Collectors.joining("\n"));
        String body = blocks.stream().filter(b -> !aside(b)).flatMap(b -> text(b).stream())
                .collect(Collectors.joining("\n"));
        return Docx.of(header, List.of(List.of(side, body)));
    }

    /** Les lignes d'un bloc, titre compris. */
    private static List<String> text(CvCorpus.Block block) {
        if (block.title() == null) {
            return block.lines();
        }
        return Stream.concat(Stream.of(block.title()), block.lines().stream()).toList();
    }

    private static final int WIDTH = 1240;

    /** Une page photographiée à 150 points par pouce, légèrement de travers, sur un fond grisé. */
    private static byte[] png(CvCorpus.Person person) throws IOException {
        boolean rtl = person.language().equals("ar");
        record Drawn(String text, Font font, int height) {
        }
        List<Drawn> lines = new ArrayList<>();
        Font name = new Font("DejaVu Sans", Font.BOLD, 40);
        Font title = new Font("DejaVu Sans", Font.BOLD, 28);
        Font text = new Font("DejaVu Sans", Font.PLAIN, 22);
        for (CvCorpus.Block block : person.cv()) {
            List<String> content = block.lines();
            if (block.title() == null) {
                lines.add(new Drawn(content.getFirst(), name, 60));
                content = content.subList(1, content.size());
            } else {
                lines.add(new Drawn(block.title(), title, 62));
            }
            content.forEach(line -> lines.add(new Drawn(line, text, 36)));
        }
        int height = Math.max(1754, lines.stream().mapToInt(Drawn::height).sum() + 200);

        BufferedImage image = new BufferedImage(WIDTH, height, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(244, 244, 244));
        g.fillRect(0, 0, WIDTH, height);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Random random = new Random(person.number());
        g.rotate(Math.toRadians(random.nextDouble() * 0.8 - 0.4), WIDTH / 2.0, height / 2.0);
        g.setColor(new Color(30, 30, 30));
        FontRenderContext context = g.getFontRenderContext();
        int y = 110;
        for (Drawn line : lines) {
            if (!line.text().isEmpty()) {
                TextLayout layout = new TextLayout(line.text(), line.font(), context);
                float x = rtl ? WIDTH - 90 - layout.getAdvance() : 90;
                layout.draw(g, x, y);
            }
            y += line.height();
        }
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
