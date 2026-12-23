package ma.talenthub.shared.upload;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("talenthub.antivirus")
public record AntivirusProperties(String mode, String host, int port) {
}
