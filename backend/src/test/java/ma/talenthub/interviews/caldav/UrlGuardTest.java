package ma.talenthub.interviews.caldav;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UrlGuardTest {

    private static UrlGuard guard(boolean allowPrivate) {
        return new UrlGuard(new CalendarProperties(Duration.ofMinutes(2), allowPrivate, Duration.ofSeconds(5),
                "https://meet.jit.si"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "http://8.8.8.8/dav/", "ftp://8.8.8.8/", "https://localhost/", "https://127.0.0.1/", "https://10.1.2.3/",
        "https://192.168.1.10:5232/", "https://172.16.0.4/", "https://169.254.169.254/latest/meta-data",
        "https://100.64.0.1/", "https://[::1]/", "https://[fd00::1]/", "https://0.0.0.0/",
        "https://admin:secret@8.8.8.8/", "file:///etc/passwd"
    })
    void addressesOfTheInternalNetworkAreRefused(String address) {
        assertThatThrownBy(() -> guard(false).parse(address)).isInstanceOf(CalDavException.class);
    }

    @Test
    void aPublicServerIsAcceptedInHttps() {
        assertThat(guard(false).parse("8.8.8.8/dav/").toString()).isEqualTo("https://8.8.8.8/dav/");
    }

    @Test
    void developmentAllowsALocalServer() {
        assertThat(guard(true).parse("http://localhost:5232/omar/").getPort()).isEqualTo(5232);
    }
}
