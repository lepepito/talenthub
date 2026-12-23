package ma.talenthub.talent.domain;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import ma.talenthub.candidates.CandidatesMerged;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.ConsentWithdrawn;
import ma.talenthub.talent.CandidateLabelsChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class TalentListeners {

    private final CandidateTagRepository tags;
    private final TalentPoolMemberRepository members;
    private final ReminderRepository reminders;
    private final ApplicationEventPublisher publisher;

    TalentListeners(CandidateTagRepository tags, TalentPoolMemberRepository members, ReminderRepository reminders,
            ApplicationEventPublisher publisher) {
        this.tags = tags;
        this.members = members;
        this.reminders = reminders;
        this.publisher = publisher;
    }

    /** Le retrait de l'accord sort la personne de tous les viviers. */
    @EventListener
    void on(ConsentWithdrawn event) {
        if (event.purpose() == ConsentPurpose.TALENT_POOL) {
            List<TalentPoolMember> memberships = members.findByCandidateIdIn(List.of(event.candidateId()));
            if (!memberships.isEmpty()) {
                members.deleteAll(memberships);
                publisher.publishEvent(new CandidateLabelsChanged(event.candidateId()));
            }
        }
    }

    /** Fusion de profils : étiquettes, viviers et relances rejoignent le profil gardé, sans doublon. */
    @EventListener
    void on(CandidatesMerged event) {
        UUID kept = event.keptId();
        UUID absorbed = event.absorbedId();
        Set<String> labels = tags.findByCandidateIdIn(List.of(kept)).stream()
                .map(t -> t.label().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        for (CandidateTag tag : tags.findByCandidateIdIn(List.of(absorbed))) {
            if (labels.contains(tag.label().toLowerCase(Locale.ROOT))) {
                tags.delete(tag);
            } else {
                tag.moveTo(kept);
            }
        }
        Set<UUID> pooled = members.findByCandidateIdIn(List.of(kept)).stream()
                .map(TalentPoolMember::poolId)
                .collect(Collectors.toSet());
        for (TalentPoolMember member : members.findByCandidateIdIn(List.of(absorbed))) {
            if (pooled.contains(member.poolId())) {
                members.delete(member);
            } else {
                member.moveTo(kept);
            }
        }
        reminders.findByCandidateIdIn(List.of(absorbed)).forEach(r -> r.moveTo(kept));
        publisher.publishEvent(new CandidateLabelsChanged(kept));
    }
}
