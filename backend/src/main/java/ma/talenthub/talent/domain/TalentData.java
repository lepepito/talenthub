package ma.talenthub.talent.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Étiquettes, viviers et relances d'une personne. */
@Component
@Order(75)
class TalentData implements PersonalData {

    record Relance(LocalDate le, String note, boolean faite) {
    }

    private final CandidateTagRepository tags;
    private final TalentPoolRepository pools;
    private final TalentPoolMemberRepository members;
    private final ReminderRepository reminders;

    TalentData(CandidateTagRepository tags, TalentPoolRepository pools, TalentPoolMemberRepository members,
            ReminderRepository reminders) {
        this.tags = tags;
        this.pools = pools;
        this.members = members;
        this.reminders = reminders;
    }

    @Override
    public String section() {
        return "viviers";
    }

    @Override
    public Object export(DataSubject subject) {
        Map<java.util.UUID, String> names = pools.findAll().stream()
                .collect(Collectors.toMap(TalentPool::getId, TalentPool::name));
        return Map.of(
                "etiquettes", tags.findByCandidateIdIn(subject.profileIds()).stream().map(CandidateTag::label).toList(),
                "listes", members.findByCandidateIdIn(subject.profileIds()).stream()
                        .map(m -> names.get(m.poolId()))
                        .toList(),
                "relances", reminders.findByCandidateIdIn(subject.profileIds()).stream()
                        .map(r -> new Relance(r.dueOn(), r.note(), r.doneAt() != null))
                        .toList());
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        tags.deleteAll(tags.findByCandidateIdIn(subject.profileIds()));
        members.deleteAll(members.findByCandidateIdIn(subject.profileIds()));
        reminders.deleteAll(reminders.findByCandidateIdIn(List.copyOf(subject.profileIds())));
    }
}
