package ma.talenthub.shared.upload;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class AntivirusConfig {

    @Bean
    VirusScanner virusScanner(AntivirusProperties properties) {
        return "clamav".equalsIgnoreCase(properties.mode())
                ? new ClamAvScanner(properties.host(), properties.port())
                : new BasicVirusScanner();
    }
}
