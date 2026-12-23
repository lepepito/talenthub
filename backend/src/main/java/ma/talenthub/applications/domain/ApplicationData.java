package ma.talenthub.applications.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.persistence.RowJournal;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Candidatures d'une personne et leur historique. */
@Component
@Order(20)
class ApplicationData implements PersonalData {

    record Candidature(String offre, String statut, String origine, String precisionOrigine, String langue,
            Instant deposeeLe, String lettreDeMotivation, List<Reponse> reponses, Integer pretentionsSalariales,
            String disponibilite, String motifDuRefus, String commentaireDuRefus, Integer score,
            List<String> criteresNonRemplis, List<Etape> historique) {
    }

    record Reponse(String question, String reponse) {
    }

    record Etape(String evenement, Instant le, Map<String, String> details) {
    }

    private final JobApplicationRepository applications;
    private final ApplicationEventRepository events;
    private final CandidateMergeRepository merges;
    private final RowJournal journal;
    private final OfferCatalog offers;
    private final Clock clock;

    ApplicationData(JobApplicationRepository applications, ApplicationEventRepository events,
            CandidateMergeRepository merges, RowJournal journal, OfferCatalog offers, Clock clock) {
        this.applications = applications;
        this.events = events;
        this.merges = merges;
        this.journal = journal;
        this.offers = offers;
        this.clock = clock;
    }

    @Override
    public DataSubject complete(DataSubject subject) {
        Set<UUID> ids = subject.profileIds().stream()
                .flatMap(id -> applications.findByCandidateIdOrderByAppliedAtDesc(id).stream())
                .map(JobApplication::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return subject.withApplications(ids);
    }

    @Override
    public String section() {
        return "candidatures";
    }

    @Override
    public Object export(DataSubject subject) {
        List<JobApplication> list = applications.findAllById(subject.applicationIds());
        Map<UUID, OfferView> byId = offers.byIds(list.stream().map(JobApplication::getOfferId).distinct().toList());
        Map<UUID, List<ApplicationEvent>> history = events
                .findByApplicationIdInOrderByCreatedAt(subject.applicationIds()).stream()
                .collect(Collectors.groupingBy(ApplicationEvent::applicationId));
        return list.stream().map(a -> {
            OfferView offer = byId.get(a.getOfferId());
            return new Candidature(offer == null ? null : offer.title(), a.getStatus().name(), a.getSource().name(),
                    a.getSourceDetail(), a.getLocale(), a.getAppliedAt(), a.getCoverLetter(),
                    a.getAnswers().stream().map(r -> new Reponse(r.label(), r.value())).toList(),
                    a.getExpectedSalary(), a.getAvailability() == null ? null : a.getAvailability().name(),
                    a.getRejectionReason() == null ? null : a.getRejectionReason().name(), a.getRejectionComment(),
                    a.getScore(), a.getKnockoutReasons().stream().map(KnockoutReason::label).toList(),
                    history.getOrDefault(a.getId(), List.of()).stream()
                            .map(e -> new Etape(e.getType().name(), e.getCreatedAt(), e.getDetails()))
                            .toList());
        }).toList();
    }

    /**
     * Le recrutement en cours compte comme une activité : dépôt, changement d'étape, entretien,
     * décision. Les messages envoyés par l'entreprise et les notes internes n'en sont pas une.
     */
    @Override
    public Optional<Instant> lastActivity(DataSubject subject) {
        Stream<Instant> applied = applications.findAllById(subject.applicationIds()).stream()
                .map(JobApplication::getAppliedAt);
        Stream<Instant> acted = events.findByApplicationIdInOrderByCreatedAt(subject.applicationIds()).stream()
                .filter(e -> e.getType() != ApplicationEvent.Type.MESSAGE_SENT
                        && e.getType() != ApplicationEvent.Type.NOTE_ADDED)
                .map(ApplicationEvent::getCreatedAt);
        return Stream.concat(applied, acted).max(Instant::compareTo);
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        Instant now = clock.instant();
        for (JobApplication application : applications.findAllById(subject.applicationIds())) {
            // À sa demande, la personne quitte les recrutements en cours. À l'échéance, le statut reste tel
            // quel : les statistiques ne changent pas.
            if (reason != Erasure.RETENTION && application.getStatus() == ApplicationStatus.ACTIVE) {
                application.withdraw(now);
                events.save(new ApplicationEvent(application.getId(), ApplicationEvent.Type.WITHDRAWN, null,
                        Map.of("cause", "ERASURE")));
            }
            application.erase();
        }
        events.findByApplicationIdInOrderByCreatedAt(subject.applicationIds())
                .forEach(ApplicationEvent::eraseFreeText);
        // Le journal des fusions garde d'anciennes valeurs (adresse, téléphone) : il part aussi.
        merges.findByKeptIdInOrAbsorbedIdIn(subject.profileIds(), subject.profileIds())
                .forEach(merge -> journal.forget(merge.getId()));
    }
}
