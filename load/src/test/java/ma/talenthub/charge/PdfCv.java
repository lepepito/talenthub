package ma.talenthub.charge;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Un CV PDF d'une page, avec du vrai texte à extraire, fabriqué sans bibliothèque. */
final class PdfCv {

    private static final Charset LATIN = Charset.forName("windows-1252");
    private static final int WIDTH = 95;

    private PdfCv() {
    }

    static byte[] of(String text) {
        StringBuilder page = new StringBuilder("BT /F1 10 Tf 13 TL 40 800 Td\n");
        for (String line : wrap(text)) {
            page.append('(').append(line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)"))
                    .append(") Tj T*\n");
        }
        byte[] content = page.append("ET").toString().getBytes(LATIN);

        List<byte[]> objects = List.of(
                ascii("<< /Type /Catalog /Pages 2 0 R >>"),
                ascii("<< /Type /Pages /Kids [3 0 R] /Count 1 >>"),
                ascii("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 5 0 R "
                        + "/Resources << /Font << /F1 4 0 R >> >> >>"),
                ascii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>"),
                stream(content));
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        write(pdf, ascii("%PDF-1.4\n"));
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(pdf.size());
            write(pdf, ascii((i + 1) + " 0 obj\n"));
            write(pdf, objects.get(i));
            write(pdf, ascii("\nendobj\n"));
        }
        int xref = pdf.size();
        StringBuilder trailer = new StringBuilder("xref\n0 " + (objects.size() + 1) + "\n0000000000 65535 f \n");
        offsets.forEach(offset -> trailer.append(String.format("%010d 00000 n %n", offset).replace("\r", "")));
        trailer.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R >>\nstartxref\n")
                .append(xref).append("\n%%EOF\n");
        write(pdf, ascii(trailer.toString()));
        return pdf.toByteArray();
    }

    private static List<String> wrap(String text) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\n")) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                if (!line.isEmpty() && line.length() + word.length() >= WIDTH) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                line.append(line.isEmpty() ? "" : " ").append(word);
            }
            lines.add(line.toString());
        }
        return lines;
    }

    private static byte[] stream(byte[] content) {
        ByteArrayOutputStream object = new ByteArrayOutputStream();
        write(object, ascii("<< /Length " + content.length + " >>\nstream\n"));
        write(object, content);
        write(object, ascii("\nendstream"));
        return object.toByteArray();
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private static void write(ByteArrayOutputStream out, byte[] bytes) {
        out.writeBytes(bytes);
    }
}
