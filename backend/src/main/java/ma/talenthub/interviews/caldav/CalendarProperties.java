package ma.talenthub.interviews.caldav;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Agendas externes et visioconférence.
 *
 * @param allowPrivateHosts autorise les serveurs d'agenda du réseau local et le HTTP simple
 *                          (développement et démonstration seulement)
 * @param videoBaseUrl      service de visioconférence où créer une salle par entretien
 */
@ConfigurationProperties("talenthub.calendar")
public record CalendarProperties(Duration syncInterval, boolean allowPrivateHosts, Duration requestTimeout,
        String videoBaseUrl) {
}
