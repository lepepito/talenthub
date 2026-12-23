package ma.talenthub.talent.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.support.IntegrationTest;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Avec plusieurs workers, un traitement planifié ne tourne que sur un seul à la fois. */
class ReminderTaskIT extends IntegrationTest {

    @Autowired
    private ReminderTask task;
    @Autowired
    private ReminderService reminders;
    @Autowired
    private LockProvider locks;

    @Test
    void theTaskDoesNothingWhileAnotherWorkerHoldsItsLock() throws Exception {
        // Un autre worker tient le verrou. Il est vide si la tâche planifiée vient de tourner : déjà pris.
        Optional<SimpleLock> otherWorker = locks.lock(new LockConfiguration(Instant.now(), "reminders",
                Duration.ofMinutes(1), Duration.ZERO));
        Tenant company = registerCompany("Verrou");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        Map<String, Object> form = form(offer, "Salma", "salma-verrou@exemple.ma", "yes");
        form.put("talentPool", true);
        assertThat(apply(company.slug(), offer.path("slug").asString(), form, PDF).getStatus()).isEqualTo(202);
        String candidate = send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"),
                null, 200).path("applications").path(0).path("candidateId").asString();
        send(company, post("/api/v1/candidates/" + candidate + "/reminders"), """
                {"dueOn":"%s","note":"Rappeler"}""".formatted(LocalDate.now(ZoneId.of("Africa/Casablanca"))), 201);

        task.remind();

        // La relance n'a pas été envoyée : elle attend toujours son tour.
        assertThat(TenantContext.call(company.companyId(), () -> reminders.notifyDue())).isEqualTo(1);
        otherWorker.ifPresent(SimpleLock::unlock);
    }
}
