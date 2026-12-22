package ma.talenthub;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Vérifie que les modules ne dépendent que des API publiques les uns des autres, sans cycle. */
class ModularityTest {

    @Test
    void modulesRespectTheirBoundaries() {
        ApplicationModules.of(TalentHubApplication.class).verify();
    }
}
