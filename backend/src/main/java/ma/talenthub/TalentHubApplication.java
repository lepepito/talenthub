package ma.talenthub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.modulith.Modulithic;

@Modulithic(sharedModules = "shared")
@ConfigurationPropertiesScan
@SpringBootApplication
public class TalentHubApplication {

    public static void main(String[] args) {
        SpringApplication.run(TalentHubApplication.class, args);
    }
}
