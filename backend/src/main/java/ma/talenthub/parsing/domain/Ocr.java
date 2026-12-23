package ma.talenthub.parsing.domain;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Lecture du texte d'une image avec tesseract, lancé comme un processus séparé et borné en temps. */
@Component
class Ocr {

    private static final Logger log = LoggerFactory.getLogger(Ocr.class);

    /** Au-delà, une image « bombe » coûterait trop de mémoire à décoder. */
    private static final long MAX_PIXELS = 40_000_000;
    private static final int MIN_WIDTH = 1600;

    private final OcrProperties properties;

    Ocr(OcrProperties properties) {
        this.properties = properties;
    }

    String read(byte[] image) throws IOException, InterruptedException {
        return run(prepare(image));
    }

    /** Une petite image (photo de CV, capture d'écran) est agrandie : tesseract la lit bien mieux. */
    private static byte[] prepare(byte[] image) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(image))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new IOException("Image illisible");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if ((long) width * height > MAX_PIXELS) {
                    throw new IOException("Image trop grande pour être analysée");
                }
                if (width >= MIN_WIDTH) {
                    return image;
                }
                double scale = Math.min((double) MIN_WIDTH / width, 3);
                return png(scaled(reader.read(0), (int) (width * scale), (int) (height * scale)));
            } finally {
                reader.dispose();
            }
        }
    }

    private static BufferedImage scaled(BufferedImage source, int width, int height) {
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
        var graphics = target.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        return target;
    }

    static byte[] png(BufferedImage image) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String run(byte[] image) throws IOException, InterruptedException {
        // La sortie passe par un fichier : un tube plein bloquerait le processus.
        Path output = Files.createTempFile("ocr-", ".txt");
        try {
            Process process = new ProcessBuilder(properties.command(), "stdin", "stdout", "-l", properties.languages(),
                    "--psm", "3")
                    .redirectOutput(output.toFile())
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            try (OutputStream stdin = process.getOutputStream()) {
                stdin.write(image);
            }
            if (!process.waitFor(properties.timeout().toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                throw new IOException("Reconnaissance optique trop longue");
            }
            if (process.exitValue() != 0) {
                log.warn("tesseract a échoué avec le code {}", process.exitValue());
                throw new IOException("Reconnaissance optique impossible");
            }
            return Files.readString(output, StandardCharsets.UTF_8);
        } finally {
            Files.deleteIfExists(output);
        }
    }
}
