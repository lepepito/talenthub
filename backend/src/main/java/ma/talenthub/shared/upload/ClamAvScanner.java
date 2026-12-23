package ma.talenthub.shared.upload;

import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import ma.talenthub.shared.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;

/** Client de ClamAV (commande INSTREAM). Si ClamAV ne répond pas, le fichier est refusé. */
class ClamAvScanner implements VirusScanner {

    private static final Logger log = LoggerFactory.getLogger(ClamAvScanner.class);
    private static final int CHUNK = 64 * 1024;

    private final String host;
    private final int port;

    ClamAvScanner(String host, int port) {
        this.host = host;
        this.port = port;
    }

    @Override
    public Optional<String> findThreat(byte[] content) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 3_000);
            socket.setSoTimeout(30_000);
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            out.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
            for (int offset = 0; offset < content.length; offset += CHUNK) {
                int length = Math.min(CHUNK, content.length - offset);
                out.writeInt(length);
                out.write(content, offset, length);
            }
            out.writeInt(0);
            out.flush();
            String reply = new String(socket.getInputStream().readAllBytes(), StandardCharsets.US_ASCII)
                    .replace("\0", "").strip();
            if (reply.endsWith("OK")) {
                return Optional.empty();
            }
            if (reply.endsWith("FOUND")) {
                return Optional.of(reply.substring(reply.indexOf(':') + 1, reply.length() - "FOUND".length()).strip());
            }
            throw new IOException("Réponse inattendue : " + reply);
        } catch (IOException e) {
            log.error("Antivirus indisponible : {}", e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "upload.scanner_unavailable",
                    "L'analyse antivirus est indisponible, réessayez dans quelques minutes");
        }
    }
}
